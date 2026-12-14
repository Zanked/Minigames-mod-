package com.example.miniconsole.fps.app;

/** Коды клавиш GLFW (без зависимости от LWJGL). */
public final class Keys {
    private Keys() {}

    public static final int SPACE = 32, APOSTROPHE = 39, COMMA = 44, MINUS = 45, PERIOD = 46, SLASH = 47,
            N0 = 48, N1 = 49, N2 = 50, N3 = 51, N4 = 52, N5 = 53, N6 = 54, N7 = 55, N8 = 56, N9 = 57,
            A = 65, B = 66, C = 67, D = 68, E = 69, F = 70, G = 71, H = 72, I = 73, J = 74, K = 75, L = 76, M = 77,
            N = 78, O = 79, P = 80, Q = 81, R = 82, S = 83, T = 84, U = 85, V = 86, W = 87, X = 88, Y = 89, Z = 90,
            GRAVE = 96, ESCAPE = 256, ENTER = 257, TAB = 258, BACKSPACE = 259, DELETE = 261, RIGHT = 262, LEFT = 263,
            DOWN = 264, UP = 265, F1 = 290, F2 = 291, F3 = 292, KP_ENTER = 335, LSHIFT = 340, LCTRL = 341, LALT = 342,
            RSHIFT = 344, RCTRL = 345;

    public static String name(int k) {
        if (k >= A && k <= Z) return String.valueOf((char) k);
        if (k >= N0 && k <= N9) return String.valueOf((char) k);
        return switch (k) {
            case SPACE -> "Space";
            case LSHIFT -> "Shift";
            case LCTRL -> "Ctrl";
            case LALT -> "Alt";
            case TAB -> "Tab";
            case ESCAPE -> "Esc";
            case ENTER -> "Enter";
            case GRAVE -> "`";
            default -> "#" + k;
        };
    }
}
