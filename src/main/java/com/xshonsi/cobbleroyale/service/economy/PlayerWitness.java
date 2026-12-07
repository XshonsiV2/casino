package com.xshonsi.cobbleroyale.service.economy;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public interface PlayerWitness {
    Witness cobbleroyale$getWitness();

    void cobbleroyale$setWitness(Witness witness);

    record Witness(UUID journal, long operation, boolean ambiguous) {
        private static final String KEY = "CobbleRoyaleEconomy";
        public static final Witness NONE = new Witness(null, 0, false);
        private static final Witness MALFORMED = new Witness(null, 0, true);

        public static Witness read(CompoundTag playerData) {
            if (!playerData.contains(KEY)) {
                return NONE;
            }
            if (!playerData.contains(KEY, Tag.TAG_COMPOUND)) {
                return MALFORMED;
            }
            CompoundTag tag = playerData.getCompound(KEY);
            if (!tag.hasUUID("journal") || !tag.contains("operation", Tag.TAG_LONG) || tag.getLong("operation") < 1
                    || !tag.contains("ambiguous", Tag.TAG_BYTE)) {
                return MALFORMED;
            }
            return new Witness(tag.getUUID("journal"), tag.getLong("operation"), tag.getBoolean("ambiguous"));
        }

        public void write(CompoundTag playerData) {
            if (equals(NONE)) {
                return;
            }
            CompoundTag tag = new CompoundTag();
            if (journal != null) {
                tag.putUUID("journal", journal);
            }
            tag.putLong("operation", operation);
            tag.putBoolean("ambiguous", ambiguous);
            playerData.put(KEY, tag);
        }
    }
}
