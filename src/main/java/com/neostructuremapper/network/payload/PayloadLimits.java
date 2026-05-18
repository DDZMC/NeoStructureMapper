package com.neostructuremapper.network.payload;

final class PayloadLimits {
    static final int LARGE_JSON = 64 * 1024 * 1024;
    static final int ACTION_JSON = 4 * 1024 * 1024;

    private PayloadLimits() {
    }
}
