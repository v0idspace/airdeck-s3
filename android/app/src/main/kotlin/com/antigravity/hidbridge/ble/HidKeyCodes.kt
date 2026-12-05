package com.antigravity.hidbridge.ble

object HidKeyCodes {
    // Modifier bitmasks (HID boot/report standard)
    const val MOD_NONE = 0x00
    const val MOD_LCTRL = 0x01
    const val MOD_LSHIFT = 0x02
    const val MOD_LALT = 0x04
    const val MOD_LGUI = 0x08
    const val MOD_RCTRL = 0x10
    const val MOD_RSHIFT = 0x20
    const val MOD_RALT = 0x40
    const val MOD_RGUI = 0x80

    // USB HID Keyboard/Keypad Usage Page (0x07)
    const val KEY_A = 0x04
    const val KEY_B = 0x05
    const val KEY_C = 0x06
    const val KEY_D = 0x07
    const val KEY_E = 0x08
    const val KEY_F = 0x09
    const val KEY_G = 0x0A
    const val KEY_H = 0x0B
    const val KEY_I = 0x0C
    const val KEY_J = 0x0D
    const val KEY_K = 0x0E
    const val KEY_L = 0x0F
    const val KEY_M = 0x10
    const val KEY_N = 0x11
    const val KEY_O = 0x12
    const val KEY_P = 0x13
    const val KEY_Q = 0x14
    const val KEY_R = 0x15
    const val KEY_S = 0x16
    const val KEY_T = 0x17
    const val KEY_U = 0x18
    const val KEY_V = 0x19
    const val KEY_W = 0x1A
    const val KEY_X = 0x1B
    const val KEY_Y = 0x1C
    const val KEY_Z = 0x1D

    const val KEY_1 = 0x1E
    const val KEY_2 = 0x1F
    const val KEY_3 = 0x20
    const val KEY_4 = 0x21
    const val KEY_5 = 0x22
    const val KEY_6 = 0x23
    const val KEY_7 = 0x24
    const val KEY_8 = 0x25
    const val KEY_9 = 0x26
    const val KEY_0 = 0x27

    const val KEY_ENTER = 0x28
    const val KEY_ESC = 0x29
    const val KEY_BACKSPACE = 0x2A
    const val KEY_TAB = 0x2B
    const val KEY_SPACE = 0x2C
    const val KEY_MINUS = 0x2D
    const val KEY_EQUAL = 0x2E
    const val KEY_LEFT_BRACKET = 0x2F
    const val KEY_RIGHT_BRACKET = 0x30
    const val KEY_BACKSLASH = 0x31
    const val KEY_SEMICOLON = 0x33
    const val KEY_APOSTROPHE = 0x34
    const val KEY_GRAVE = 0x35
    const val KEY_COMMA = 0x36
    const val KEY_PERIOD = 0x37
    const val KEY_SLASH = 0x38
    const val KEY_CAPS_LOCK = 0x39

    const val KEY_F1 = 0x3A
    const val KEY_F2 = 0x3B
    const val KEY_F3 = 0x3C
    const val KEY_F4 = 0x3D
    const val KEY_F5 = 0x3E
    const val KEY_F6 = 0x3F
    const val KEY_F7 = 0x40
    const val KEY_F8 = 0x41
    const val KEY_F9 = 0x42
    const val KEY_F10 = 0x43
    const val KEY_F11 = 0x44
    const val KEY_F12 = 0x45

    const val KEY_PRINT_SCREEN = 0x46
    const val KEY_SCROLL_LOCK = 0x47
    const val KEY_PAUSE = 0x48
    const val KEY_INSERT = 0x49
    const val KEY_HOME = 0x4A
    const val KEY_PAGE_UP = 0x4B
    const val KEY_DELETE = 0x4C
    const val KEY_END = 0x4D
    const val KEY_PAGE_DOWN = 0x4E
    const val KEY_RIGHT = 0x4F
    const val KEY_LEFT = 0x50
    const val KEY_DOWN = 0x51
    const val KEY_UP = 0x52
    const val KEY_MENU = 0x65

    // Consumer Control Usage Page (0x0C)
    const val CONSUMER_POWER = 0x0030
    const val CONSUMER_BRIGHTNESS_UP = 0x006F
    const val CONSUMER_BRIGHTNESS_DOWN = 0x0070
    const val CONSUMER_NEXT = 0x00B5
    const val CONSUMER_PREV = 0x00B6
    const val CONSUMER_STOP = 0x00B7
    const val CONSUMER_PLAY_PAUSE = 0x00CD
    const val CONSUMER_MUTE = 0x00E2
    const val CONSUMER_VOLUME_UP = 0x00E9 // Also standard mobile camera shutter trigger
    const val CONSUMER_VOLUME_DOWN = 0x00EA
    const val CONSUMER_SEARCH = 0x0221
    const val CONSUMER_HOME = 0x0223
    const val CONSUMER_BACK = 0x0224

    // Gamepad Button Bitmasks (matching TinyUSB hid_gamepad_button_bm_t)
    const val GP_A = 1 shl 0
    const val GP_B = 1 shl 1
    const val GP_X = 1 shl 3
    const val GP_Y = 1 shl 4
    const val GP_L1 = 1 shl 6
    const val GP_R1 = 1 shl 7
    const val GP_L2 = 1 shl 8
    const val GP_R2 = 1 shl 9
    const val GP_SELECT = 1 shl 10
    const val GP_START = 1 shl 11
    const val GP_MODE = 1 shl 12
    const val GP_L3 = 1 shl 13
    const val GP_R3 = 1 shl 14

    // Gamepad Hat Switch Directions
    const val HAT_CENTER = 0
    const val HAT_UP = 1
    const val HAT_UP_RIGHT = 2
    const val HAT_RIGHT = 3
    const val HAT_DOWN_RIGHT = 4
    const val HAT_DOWN = 5
    const val HAT_DOWN_LEFT = 6
    const val HAT_LEFT = 7
    const val HAT_UP_LEFT = 8
}
