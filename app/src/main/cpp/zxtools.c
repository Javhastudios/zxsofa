/*
 * Herramientas de cinta (sin necesidad de tener el emulador en marcha), con libspectrum:
 * audio WAV con la señal exacta de cualquier cinta (también turbos y protecciones),
 * información de los bloques para el inspector, conversión a TAP/TZX y unión de cintas.
 */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdarg.h>
#include <libspectrum.h>

#include "zxtools.h"

#define CPU_HZ 3500000ULL
#define MAX_SECONDS (90 * 60)

/* ---- utilidades ---- */

typedef struct { char *s; size_t len, cap; } strbuf;

static void sb_printf(strbuf *b, const char *fmt, ...)
{
   va_list ap;
   int n;
   for (;;)
   {
      size_t room = b->cap - b->len;
      va_start(ap, fmt);
      n = vsnprintf(b->s ? b->s + b->len : NULL, b->s ? room : 0, fmt, ap);
      va_end(ap);
      if (n < 0) return;
      if (b->s && (size_t)n < room) { b->len += n; return; }
      b->cap = (b->cap + n + 1) * 2;
      b->s = realloc(b->s, b->cap);
      if (!b->s) { b->len = b->cap = 0; return; }
   }
}

/* Texto sin tabuladores ni saltos de línea (son los separadores) */
static void sb_clean(strbuf *b, const char *t)
{
   char tmp[256];
   size_t i = 0;
   for (; t && *t && i < sizeof tmp - 1; t++)
      tmp[i++] = (*t == '\t' || *t == '\n' || *t == '\r') ? ' ' : *t;
   tmp[i] = 0;
   sb_printf(b, "%s", tmp);
}

static unsigned char *read_file(const char *path, size_t *len)
{
   FILE *f = fopen(path, "rb");
   unsigned char *buf;
   long n;
   if (!f) return NULL;
   fseek(f, 0, SEEK_END);
   n = ftell(f);
   fseek(f, 0, SEEK_SET);
   if (n <= 0) { fclose(f); return NULL; }
   buf = malloc(n);
   if (buf && fread(buf, 1, n, f) != (size_t)n) { free(buf); buf = NULL; }
   fclose(f);
   *len = n;
   return buf;
}

static int write_file(const char *path, const void *data, size_t len)
{
   FILE *f = fopen(path, "wb");
   int ok;
   if (!f) return 0;
   ok = fwrite(data, 1, len, f) == len;
   return fclose(f) == 0 && ok;
}

/*
 * El manejador de errores por defecto de libspectrum aborta el proceso ante un error
 * «lógico» (p. ej. al preguntar la posición de una cinta que ya terminó). Para las
 * herramientas usamos uno que solo lo apunta: un error no debe cerrar la app.
 */
static libspectrum_error tools_error(libspectrum_error error, const char *format, va_list ap)
{
   fprintf(stderr, "libspectrum (herramientas): ");
   vfprintf(stderr, format, ap);
   fprintf(stderr, "\n");
   return LIBSPECTRUM_ERROR_NONE;
}

static libspectrum_error_function_t saved_error;

static void tools_begin(void)
{
   saved_error = libspectrum_error_function;
   libspectrum_error_function = tools_error;
}

static void tools_end(void)
{
   libspectrum_error_function = saved_error;
}

static libspectrum_tape *open_tape(const char *path)
{
   size_t len = 0;
   unsigned char *buf;
   libspectrum_tape *tape;
   libspectrum_init();
   buf = read_file(path, &len);
   if (!buf) return NULL;
   tape = libspectrum_tape_alloc();
   if (libspectrum_tape_read(tape, buf, len, LIBSPECTRUM_ID_UNKNOWN, path))
   {
      libspectrum_tape_free(tape);
      tape = NULL;
   }
   free(buf);
   return tape;
}

static int is_turbo_type(libspectrum_tape_type t)
{
   switch (t)
   {
   case LIBSPECTRUM_TAPE_BLOCK_TURBO:
   case LIBSPECTRUM_TAPE_BLOCK_PURE_TONE:
   case LIBSPECTRUM_TAPE_BLOCK_PULSES:
   case LIBSPECTRUM_TAPE_BLOCK_PURE_DATA:
   case LIBSPECTRUM_TAPE_BLOCK_RAW_DATA:
   case LIBSPECTRUM_TAPE_BLOCK_GENERALISED_DATA:
   case LIBSPECTRUM_TAPE_BLOCK_RLE_PULSE:
   case LIBSPECTRUM_TAPE_BLOCK_PULSE_SEQUENCE:
   case LIBSPECTRUM_TAPE_BLOCK_DATA_BLOCK:
      return 1;
   default:
      return 0;
   }
}

/* ¿Bloque que no se puede guardar en un .tap? */
static int lost_in_tap(libspectrum_tape_type t)
{
   switch (t)
   {
   case LIBSPECTRUM_TAPE_BLOCK_ROM:
   case LIBSPECTRUM_TAPE_BLOCK_TURBO:
   case LIBSPECTRUM_TAPE_BLOCK_PURE_DATA:
      return 0;
   default:
      return is_turbo_type(t);
   }
}

/* Nombre y tipo si el bloque es una cabecera estándar de 19 bytes */
static void header_info(libspectrum_tape_block *b, char *name, int *kind)
{
   libspectrum_tape_type t = libspectrum_tape_block_type(b);
   name[0] = 0;
   *kind = -1;
   if (t == LIBSPECTRUM_TAPE_BLOCK_ROM || t == LIBSPECTRUM_TAPE_BLOCK_TURBO || t == LIBSPECTRUM_TAPE_BLOCK_PURE_DATA)
   {
      libspectrum_byte *d = libspectrum_tape_block_data(b);
      size_t n = libspectrum_tape_block_data_length(b);
      if (d && n == 19 && d[0] == 0 && d[1] <= 3)
      {
         int i;
         for (i = 0; i < 10; i++)
            name[i] = (d[2 + i] >= 32 && d[2 + i] < 127) ? d[2 + i] : ' ';
         name[10] = 0;
         for (i = 9; i >= 0 && name[i] == ' '; i--) name[i] = 0;
         *kind = d[1];
      }
   }
}

/* ---- WAV ---- */

typedef struct {
   FILE *f;
   int rate, invert;
   unsigned long long samples;
   short buf[4096];
   int n;
} wav_out;

static void wav_put(wav_out *w, short v, unsigned long long count)
{
   if (!w->f) { w->samples += count; return; }
   while (count--)
   {
      w->buf[w->n++] = v;
      if (w->n == (int)(sizeof w->buf / sizeof w->buf[0]))
      {
         fwrite(w->buf, sizeof(short), w->n, w->f);
         w->n = 0;
      }
      w->samples++;
   }
}

static void wav_header(FILE *f, int rate, unsigned long long samples)
{
   unsigned char h[44];
   unsigned int data = (unsigned int)(samples * 2), v;
   memcpy(h, "RIFF", 4);
   v = 36 + data; memcpy(h + 4, &v, 4);
   memcpy(h + 8, "WAVEfmt ", 8);
   v = 16; memcpy(h + 16, &v, 4);
   h[20] = 1; h[21] = 0;           /* PCM */
   h[22] = 1; h[23] = 0;           /* mono */
   v = rate; memcpy(h + 24, &v, 4);
   v = rate * 2; memcpy(h + 28, &v, 4);
   h[32] = 2; h[33] = 0;
   h[34] = 16; h[35] = 0;
   memcpy(h + 36, "data", 4);
   memcpy(h + 40, &data, 4);
   fseek(f, 0, SEEK_SET);
   fwrite(h, 1, 44, f);
}

/*
 * Recorre la cinta flanco a flanco. Si wav_path no es NULL escribe el audio.
 * Devuelve un texto (liberar con zx_tool_free) con una línea por dato, separado por tabuladores:
 *   I <campo> <valor>                      información de la cinta (título, editor, año…)
 *   B <n> <tipo> <descripción> <bytes> <nombre> <cabecera> <turbo> <tstates> <muestra>
 *   S <muestra> <48>                       la cinta pide parar (multicarga)
 *   T <tstates> <muestras> <frecuencia>
 */
static char *zx_tool_scan_impl(const char *path, const char *wav_path, int rate, int invert)
{
   static const char *info_names[] = {
      "title", "publisher", "author", "year", "language", "type", "price", "loader", "origin"
   };
   libspectrum_tape *tape = open_tape(path);
   libspectrum_tape_iterator it;
   libspectrum_tape_block *b;
   strbuf out = { 0 };
   wav_out w;
   int nblocks = 0, i, cur = -1;
   unsigned long long *block_t, *block_start;
   unsigned long long t_total = 0, max_t = CPU_HZ * MAX_SECONDS;
   int level = 0;

   if (!tape) return NULL;
   if (rate <= 0) rate = 44100;

   memset(&w, 0, sizeof w);
   w.rate = rate;
   w.invert = invert;
   if (wav_path)
   {
      w.f = fopen(wav_path, "wb");
      if (!w.f) { libspectrum_tape_free(tape); return NULL; }
      fseek(w.f, 44, SEEK_SET);
   }

   for (b = libspectrum_tape_iterator_init(&it, tape); b; b = libspectrum_tape_iterator_next(&it))
      nblocks++;
   /* Cinta vacía: libspectrum aborta si se le piden flancos */
   if (nblocks == 0)
   {
      if (w.f) { wav_header(w.f, rate, 0); fclose(w.f); }
      libspectrum_tape_free(tape);
      sb_printf(&out, "T\t0\t0\t%d\n", rate);
      return out.s;
   }
   block_t = calloc(nblocks + 1, sizeof *block_t);
   block_start = calloc(nblocks + 1, sizeof *block_start);

   /* Rebobinar al principio */
   libspectrum_tape_nth_block(tape, 0);

   for (;;)
   {
      libspectrum_dword ts = 0;
      int flags = 0, pos = 0;
      unsigned long long s0, s1, len;
      short v;

      libspectrum_tape_position(&pos, tape);
      if (pos != cur && pos >= 0 && pos < nblocks)
      {
         cur = pos;
         if (!block_start[cur]) block_start[cur] = w.samples + 1; /* +1: 0 = sin empezar */
      }

      if (libspectrum_tape_get_next_edge(&ts, &flags, tape)) break;

      s0 = t_total * rate / CPU_HZ;
      t_total += ts;
      s1 = t_total * rate / CPU_HZ;
      len = s1 - s0;
      if (cur >= 0 && cur < nblocks) block_t[cur] += ts;

      /* Nivel durante este tramo; en silencios largos (pausas) se deja en reposo */
      v = level ? (invert ? -28000 : 28000) : (invert ? 28000 : -28000);
      if (len > (unsigned long long)rate / 500)
      {
         unsigned long long on = rate / 1000;
         wav_put(&w, v, on);
         wav_put(&w, 0, len - on);
      }
      else
         wav_put(&w, v, len);

      if (!(flags & LIBSPECTRUM_TAPE_FLAGS_NO_EDGE)) level = !level;
      if (flags & LIBSPECTRUM_TAPE_FLAGS_LEVEL_LOW) level = 0;
      if (flags & LIBSPECTRUM_TAPE_FLAGS_LEVEL_HIGH) level = 1;

      if ((flags & (LIBSPECTRUM_TAPE_FLAGS_STOP | LIBSPECTRUM_TAPE_FLAGS_STOP48)) && !(flags & LIBSPECTRUM_TAPE_FLAGS_TAPE))
      {
         sb_printf(&out, "S\t%llu\t%d\n", w.samples, (flags & LIBSPECTRUM_TAPE_FLAGS_STOP48) ? 1 : 0);
         wav_put(&w, 0, rate); /* un segundo de silencio en la parada */
      }
      if (flags & LIBSPECTRUM_TAPE_FLAGS_TAPE) break;
      if (t_total > max_t) break;
   }
   wav_put(&w, 0, rate / 2);

   if (w.f)
   {
      if (w.n) fwrite(w.buf, sizeof(short), w.n, w.f);
      wav_header(w.f, rate, w.samples);
      fclose(w.f);
   }

   /* Información de la cinta (bloque «archive info» de los TZX) */
   for (b = libspectrum_tape_iterator_init(&it, tape); b; b = libspectrum_tape_iterator_next(&it))
   {
      if (libspectrum_tape_block_type(b) == LIBSPECTRUM_TAPE_BLOCK_ARCHIVE_INFO)
      {
         size_t k, n = libspectrum_tape_block_count(b);
         for (k = 0; k < n; k++)
         {
            int id = libspectrum_tape_block_ids(b, k);
            const char *txt = libspectrum_tape_block_texts(b, k);
            if (!txt) continue;
            sb_printf(&out, "I\t%s\t", (id >= 0 && id < 9) ? info_names[id] : (id == 0xff ? "comment" : "other"));
            sb_clean(&out, txt);
            sb_printf(&out, "\n");
         }
      }
   }

   for (b = libspectrum_tape_iterator_init(&it, tape), i = 0; b; b = libspectrum_tape_iterator_next(&it), i++)
   {
      char desc[128], name[11];
      int kind;
      libspectrum_tape_type t = libspectrum_tape_block_type(b);
      size_t bytes = 0;
      if (libspectrum_tape_block_description(desc, sizeof desc, b)) strcpy(desc, "?");
      if (t == LIBSPECTRUM_TAPE_BLOCK_ROM || t == LIBSPECTRUM_TAPE_BLOCK_TURBO ||
          t == LIBSPECTRUM_TAPE_BLOCK_PURE_DATA || t == LIBSPECTRUM_TAPE_BLOCK_RAW_DATA)
         bytes = libspectrum_tape_block_data_length(b);
      header_info(b, name, &kind);
      sb_printf(&out, "B\t%d\t%d\t", i, (int)t);
      sb_clean(&out, desc);
      sb_printf(&out, "\t%u\t", (unsigned)bytes);
      sb_clean(&out, name);
      sb_printf(&out, "\t%d\t%d\t%llu\t%lld\n", kind, is_turbo_type(t), block_t[i],
                block_start[i] ? (long long)block_start[i] - 1 : -1LL);
      if (t == LIBSPECTRUM_TAPE_BLOCK_GROUP_START && libspectrum_tape_block_text(b))
      {
         sb_printf(&out, "I\tgroup\t");
         sb_clean(&out, libspectrum_tape_block_text(b));
         sb_printf(&out, "\n");
      }
   }
   sb_printf(&out, "T\t%llu\t%llu\t%d\n", t_total, w.samples, rate);

   free(block_t);
   free(block_start);
   libspectrum_tape_free(tape);
   return out.s;
}

void zx_tool_free(char *s)
{
   free(s);
}

/* ---- conversión y unión ---- */

static libspectrum_id_t out_type(const char *fmt)
{
   return !strcmp(fmt, "tap") ? LIBSPECTRUM_ID_TAPE_TAP : LIBSPECTRUM_ID_TAPE_TZX;
}

/* Cuántos bloques con señal se perderían al guardar como .tap */
static int zx_tool_lost_in_tap_impl(const char *path)
{
   libspectrum_tape *tape = open_tape(path);
   libspectrum_tape_iterator it;
   libspectrum_tape_block *b;
   int n = 0;
   if (!tape) return -1;
   for (b = libspectrum_tape_iterator_init(&it, tape); b; b = libspectrum_tape_iterator_next(&it))
      if (lost_in_tap(libspectrum_tape_block_type(b))) n++;
   libspectrum_tape_free(tape);
   return n;
}

/* Convierte cualquier cinta a .tap o .tzx. 1 = bien. */
static int zx_tool_convert_impl(const char *in, const char *out, const char *fmt)
{
   libspectrum_tape *tape = open_tape(in);
   libspectrum_byte *buf = NULL;
   size_t len = 0;
   int ok;
   if (!tape) return 0;
   ok = !libspectrum_tape_write(&buf, &len, tape, out_type(fmt)) && buf && len;
   if (ok) ok = write_file(out, buf, len);
   libspectrum_free(buf);
   libspectrum_tape_free(tape);
   return ok;
}

/* Une varias cintas (en orden) en una sola, .tap o .tzx. 1 = bien. */
static int zx_tool_merge_impl(const char **paths, int count, const char *out, const char *fmt)
{
   unsigned char *all = NULL;
   size_t all_len = 0;
   int i, ok = 1;

   for (i = 0; i < count && ok; i++)
   {
      libspectrum_tape *tape = open_tape(paths[i]);
      libspectrum_byte *buf = NULL;
      size_t len = 0;
      if (!tape) { ok = 0; break; }
      if (libspectrum_tape_write(&buf, &len, tape, LIBSPECTRUM_ID_TAPE_TZX) || len < 10)
         ok = 0;
      else
      {
         /* Las cabeceras «ZXTape!» de la segunda en adelante sobran */
         size_t skip = all_len ? 10 : 0;
         all = realloc(all, all_len + len - skip);
         memcpy(all + all_len, buf + skip, len - skip);
         all_len += len - skip;
      }
      libspectrum_free(buf);
      libspectrum_tape_free(tape);
   }

   if (ok && !strcmp(fmt, "tap"))
   {
      libspectrum_tape *tape = libspectrum_tape_alloc();
      libspectrum_byte *buf = NULL;
      size_t len = 0;
      ok = !libspectrum_tape_read(tape, all, all_len, LIBSPECTRUM_ID_TAPE_TZX, NULL) &&
           !libspectrum_tape_write(&buf, &len, tape, LIBSPECTRUM_ID_TAPE_TAP) && len;
      if (ok) ok = write_file(out, buf, len);
      libspectrum_free(buf);
      libspectrum_tape_free(tape);
   }
   else if (ok)
      ok = write_file(out, all, all_len);

   free(all);
   return ok;
}

char *zx_tool_scan(const char *path, const char *wav_path, int rate, int invert)
{
   char * r;
   tools_begin();
   r = zx_tool_scan_impl(path, wav_path, rate, invert);
   tools_end();
   return r;
}

int zx_tool_lost_in_tap(const char *path)
{
   int r;
   tools_begin();
   r = zx_tool_lost_in_tap_impl(path);
   tools_end();
   return r;
}

int zx_tool_convert(const char *in, const char *out, const char *fmt)
{
   int r;
   tools_begin();
   r = zx_tool_convert_impl(in, out, fmt);
   tools_end();
   return r;
}

int zx_tool_merge(const char **paths, int count, const char *out, const char *fmt)
{
   int r;
   tools_begin();
   r = zx_tool_merge_impl(paths, count, out, fmt);
   tools_end();
   return r;
}
