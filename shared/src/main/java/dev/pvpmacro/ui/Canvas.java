package dev.pvpmacro.ui;

interface Canvas {
    void fill(int x1, int y1, int x2, int y2, int color);
    void text(String text, int x, int y, int color);
    void chest(int x, int y, int size);
}