package com.example.a_nvr;

/** Numeric local-subnet check for the Phase 0 user-managed hotspot route. */
public final class PhaseZeroIpv4Subnet {
    private PhaseZeroIpv4Subnet() {}

    public static boolean matches(byte[] local, byte[] remote, int prefix) {
        if (local == null || remote == null || local.length != 4 || remote.length != 4 ||
            prefix < 8 || prefix > 30) return false;
        int remaining = prefix;
        for (int i = 0; i < 4; i++) {
            int bits = Math.min(8, remaining);
            int mask = bits == 0 ? 0 : (0xff << (8 - bits)) & 0xff;
            if (((local[i] ^ remote[i]) & mask) != 0) return false;
            remaining -= bits;
        }
        return true;
    }
}
