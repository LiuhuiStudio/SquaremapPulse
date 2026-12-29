/*
 * SquaremapPulse - Unofficial zero-lag Squaremap dirty-chunk refresh bridge
 * Copyright (C) 2026 Liuhui Studio / MrGratitudeMC
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License only (GPL-3.0-only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.liuhui.sqbridge;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;

/**
 * Externalized i18n message loader for SquaremapPulse (en_US shipped default).
 */
final class Messages {

    static final String DEFAULT_LANG = "en_US";

    private final String lang;
    private final Properties bundle;

    private Messages(String lang, Properties bundle) {
        this.lang = lang;
        this.bundle = bundle;
    }

    static Messages load(String rawLang) {
        String normalized = normalizeLang(rawLang);
        Properties fallback = loadResource(DEFAULT_LANG);
        if (DEFAULT_LANG.equals(normalized)) {
            return new Messages(DEFAULT_LANG, fallback);
        }
        Properties selected = new Properties(fallback);
        Properties overlay = loadResource(normalized);
        selected.putAll(overlay);
        return new Messages(overlay.isEmpty() ? DEFAULT_LANG : normalized, selected);
    }

    static String normalizeLang(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_LANG;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        if (norm.startsWith("zh")) {
            return "zh_CN";
        }
        return DEFAULT_LANG;
    }

    private static Properties loadResource(String langCode) {
        Properties props = new Properties();
        String path = "lang/" + langCode + ".properties";
        try (InputStream in = Messages.class.getClassLoader().getResourceAsStream(path)) {
            if (in != null) {
                try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    props.load(reader);
                }
            }
        } catch (IOException ignored) {
        }
        return props;
    }

    String lang() {
        return lang;
    }

    String format(String key, String fallbackPattern, Object... args) {
        String pattern = bundle.getProperty(key, fallbackPattern);
        if (args == null || args.length == 0) {
            return pattern;
        }
        String out = pattern;
        for (int i = 0; i < args.length; i++) {
            out = out.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return out;
    }
}
