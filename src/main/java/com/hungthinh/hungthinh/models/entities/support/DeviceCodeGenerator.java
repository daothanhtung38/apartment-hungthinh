package com.hungthinh.hungthinh.models.entities.support;

import java.math.BigInteger;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public final class DeviceCodeGenerator {
    private static final BigInteger SUFFIX_RANGE = BigInteger.TEN.pow(11);

    private DeviceCodeGenerator() {}

    public static String fromNameAndId(String name, UUID id) {
        Objects.requireNonNull(id, "Device ID must be assigned before generating its code");
        String normalized = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT);
        StringBuilder prefix = new StringBuilder();
        for (String word : normalized.split("[^a-z]+")) {
            if (!word.isEmpty() && prefix.length() < 8) prefix.append(word.charAt(0));
        }
        if (prefix.isEmpty()) prefix.append("tb");
        BigInteger numericId = new BigInteger(id.toString().replace("-", ""), 16);
        return prefix + "-" + String.format(Locale.ROOT, "%011d", numericId.mod(SUFFIX_RANGE));
    }
}
