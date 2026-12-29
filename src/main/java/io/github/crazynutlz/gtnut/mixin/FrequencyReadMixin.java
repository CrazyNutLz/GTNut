package io.github.crazynutlz.gtnut.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.EOFException;
import java.io.RandomAccessFile;

/** WR-CBE 1.7.12 only. Batch the reads on the owning thread and handle.
 * No changes to file creation, sector traversal, transmitter updates or writes. */
@Mixin(targets = "codechicken.wirelessredstone.core.SaveManager", remap = false)
public abstract class FrequencyReadMixin {
    @Shadow @Final private RandomAccessFile freqMapFile;
    @Shadow private int[] freqMapOffsets;

    @Inject(method = "loadFreqMap()V", at = @At("HEAD"), require = 1, allow = 1,
            cancellable = true, remap = false)
    private void gtnut$frequencies(CallbackInfo ci) {
        RandomAccessFile file = freqMapFile;
        if (file == null || file.getClass() != RandomAccessFile.class) return;
        try {
            int[] offsets = freqMapOffsets = new int[5000];
            file.seek(0L);
            byte[] raw = new byte[offsets.length * 2];
            int decoded = 0;
            for (int filled = 0; filled < raw.length;) {
                int count = file.read(raw, filled, raw.length - filled);
                if (count <= 0) throw new EOFException();
                filled += count;
                // A partial final short advances the file pointer but must
                // not replace its slot. Keep the original exception chain.
                while (decoded + 1 < filled) {
                    int value = ((raw[decoded] & 255) << 8) | (raw[decoded + 1] & 255);
                    offsets[decoded >> 1] = value == 65535 ? -1 : value;
                    decoded += 2;
                }
            }
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        }
        ci.cancel();
    }
}
