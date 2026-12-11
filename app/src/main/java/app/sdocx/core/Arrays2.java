package app.sdocx.core;

final class Arrays2 {
    private Arrays2() {}

    static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    static byte[] slice(byte[] a, int start, int len) {
        byte[] r = new byte[len];
        System.arraycopy(a, start, r, 0, len);
        return r;
    }

    static byte[] copyTail(byte[] a, int len) {
        return slice(a, a.length - len, len);
    }
}
