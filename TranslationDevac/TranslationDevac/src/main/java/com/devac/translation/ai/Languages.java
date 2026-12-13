package com.devac.translation.ai;

import java.util.Locale;
import java.util.Set;

/** Преобразование кодов Minecraft (ru_ru) в коды модели перевода (ru). */
public final class Languages {
    private static final Set<String> SUPPORTED = Set.of(("af ak sq am ar hy az eu be bn bg my ca hr cs da nl en et fil fi "
            + "fr gl ka de el gu ha he hi hu is id it ja jv kn kk km rw ko lo lv lt mk ms ml mr mn ne no fa pl pa ro ru "
            + "sr sd si sk sl es su sw sv ta te th tr uk ur uz vi zu").split(" "));

    private Languages() {}

    /** @return код BCP-47 или null, если модель не поддерживает язык */
    public static String toModelCode(String mc) {
        if (mc == null || mc.isBlank()) return null;
        String code = mc.toLowerCase(Locale.ROOT);
        switch (code) {
            case "zh_cn": return "zh-Hans";
            case "zh_tw", "zh_hk": return "zh-Hant";
            case "pt_br": return "pt-BR";
            case "pt_pt": return "pt-PT";
            case "fil_ph", "tl_ph": return "fil";
            case "nb_no", "nn_no", "no_no": return "no";
            // шуточные варианты Minecraft
            case "en_pt", "en_ud": return null;
            default:
                String base = code.split("_")[0];
                return SUPPORTED.contains(base) ? base : null;
        }
    }
}
