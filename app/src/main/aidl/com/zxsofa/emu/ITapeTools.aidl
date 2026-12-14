package com.zxsofa.emu;

// Herramientas de cinta en un proceso aparte: si una cinta rara tumba la librería,
// solo cae ese proceso, nunca la app.
interface ITapeTools {
    String scan(String path, String wavPath, int rate, boolean invert);
    int lostInTap(String path);
    boolean convert(String input, String output, String format);
    boolean merge(in String[] inputs, String output, String format);
}
