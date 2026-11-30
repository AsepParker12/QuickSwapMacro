package com.yaff.macro;

interface IInjector {
    void destroy() = 16777114;
    void down(int x, int y) = 1;
    void up(int x, int y) = 2;
    void tap(int x, int y, int holdMs) = 3;
    // cfg: [kx, ky, wx, wy, fx, fy, frx, fry, rad, d1, d2, tap, mode, gap]
    void configure(in int[] cfg) = 4;
    void setEnabled(boolean on) = 5;
    // koordinat mentah sentuhan baru terakhir (x, y)
    int[] lastRaw() = 6;
    String status() = 7;
}
