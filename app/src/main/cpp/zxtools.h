#ifndef ZXTOOLS_H
#define ZXTOOLS_H
/* Herramientas de cinta: ver zxtools.c */
char *zx_tool_scan(const char *path, const char *wav_path, int rate, int invert);
void zx_tool_free(char *s);
int zx_tool_lost_in_tap(const char *path);
int zx_tool_convert(const char *in, const char *out, const char *fmt);
int zx_tool_merge(const char **paths, int count, const char *out, const char *fmt);
#endif
