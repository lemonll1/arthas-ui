import { ref, watch } from "vue";
import { zh } from "@/locales/zh";
import { en } from "@/locales/en";

export type Locale = "zh" | "en";

const STORAGE_KEY = "arthas.ui.locale.v1";

function loadLocale(): Locale {
  if (typeof window === "undefined") return "zh";
  try {
    const saved = window.localStorage.getItem(STORAGE_KEY);
    return saved === "en" || saved === "zh" ? saved : "zh";
  } catch (_error) {
    return "zh";
  }
}

export const locale = ref<Locale>(loadLocale());

watch(
  locale,
  (value) => {
    if (typeof document !== "undefined") {
      document.documentElement.lang = value === "zh" ? "zh-CN" : "en";
      document.documentElement.dataset.locale = value;
    }
    try {
      window.localStorage.setItem(STORAGE_KEY, value);
    } catch (_error) {
      // Keep language switching functional when storage is unavailable.
    }
  },
  { immediate: true },
);

export function setLocale(value: Locale) {
  locale.value = value;
}

const messages: Record<Locale, Record<string, string>> = { zh, en };

export function t(key: string, params?: Record<string, string | number>) {
  let text = messages[locale.value][key] ?? zh[key] ?? key;
  if (params) {
    for (const [name, value] of Object.entries(params)) {
      text = text.replaceAll(`{${name}}`, String(value));
    }
  }
  return text;
}
