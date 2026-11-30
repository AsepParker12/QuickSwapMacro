package com.yaff.macro;

interface IInjector {
    void destroy() = 16777114;
    void down(int x, int y) = 1;
    void up(int x, int y) = 2;
    void tap(int x, int y, int holdMs) = 3;
}
