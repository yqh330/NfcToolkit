package com.example.nfctoolkit;

import android.nfc.cardemulation.HostApduService;
import android.os.Bundle;

public class DemoHostApduService extends HostApduService {
    private static final byte[] SELECT_OK = {(byte) 0x90, 0x00};
    private static final byte[] NOT_SUPPORTED = {0x6A, (byte) 0x82};

    @Override
    public byte[] processCommandApdu(byte[] commandApdu, Bundle extras) {
        if (commandApdu == null || commandApdu.length < 4) return NOT_SUPPORTED;
        // Respond only to SELECT AID F0010203040506.
        byte[] aid = {(byte) 0xF0, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06};
        if (commandApdu.length >= 5 && commandApdu[1] == (byte) 0xA4) {
            for (int i = 0; i <= commandApdu.length - aid.length; i++) {
                boolean match = true;
                for (int j = 0; j < aid.length; j++) {
                    if (commandApdu[i + j] != aid[j]) { match = false; break; }
                }
                if (match) return SELECT_OK;
            }
        }
        return NOT_SUPPORTED;
    }

    @Override
    public void onDeactivated(int reason) { }
}
