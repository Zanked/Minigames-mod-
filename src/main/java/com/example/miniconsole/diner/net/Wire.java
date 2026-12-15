package com.example.miniconsole.diner.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Короткая запись и чтение байтов сообщений мультиплеера. */
public final class Wire {
    private Wire() {
    }

    public interface Writer {
        void write(DataOutputStream o) throws IOException;
    }

    public static byte[] pack(Writer w) {
        ByteArrayOutputStream b = new ByteArrayOutputStream(256);
        try (DataOutputStream o = new DataOutputStream(b)) {
            w.write(o);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return b.toByteArray();
    }

    public static DataInputStream read(byte[] data) {
        return new DataInputStream(new ByteArrayInputStream(data));
    }
}
