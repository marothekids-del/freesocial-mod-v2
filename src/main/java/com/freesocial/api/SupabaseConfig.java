package com.freesocial.api;

public record SupabaseConfig(String url, String anonKey) {
    public boolean isValid() {
        return url != null && url.startsWith("https://") && anonKey != null && !anonKey.isBlank();
    }

    public String normalizedUrl() {
        if (url == null) return "";
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
