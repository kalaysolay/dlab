package kz.damulab.passkeys;

import java.util.Optional;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;

/**
 * Связывает регистрацию аккаунта с одноразовым предложением настроить биометрический вход.
 * Для аккаунта с проверкой email флаг живёт только в browser-сессии и погашается после первого входа.
 */
public final class PasskeySetupFlow {

    private static final String SESSION_ATTRIBUTE = PasskeySetupFlow.class.getName() + ".PENDING";
    private static final Pattern MOBILE_USER_AGENT = Pattern.compile("Android|iPhone|iPad|iPod|Mobile", Pattern.CASE_INSENSITIVE);
    // Только платформы, где точно нет телефона/планшета. Macintosh сюда не входит: iPadOS Safari
    // представляется Mac, такой случай решает проверка касаний на самой странице настройки.
    private static final Pattern DESKTOP_USER_AGENT = Pattern.compile("Windows NT|X11|CrOS|Linux x86_64");

    private PasskeySetupFlow() {
    }

    /** Запоминает, что после следующего успешного входа надо открыть настройку отпечатка. */
    public static void schedule(HttpSession session) {
        session.setAttribute(SESSION_ATTRIBUTE, Boolean.TRUE);
    }

    /**
     * Погашает отложенное предложение и возвращает URL настройки биометрии.
     * Пустой результат означает обычный вход без перехода в настройку.
     */
    public static Optional<String> consumeRedirect(HttpServletRequest request, Authentication authentication) {
        HttpSession session = request.getSession(false);
        if (session == null || !Boolean.TRUE.equals(session.getAttribute(SESSION_ATTRIBUTE))) {
            return Optional.empty();
        }
        session.removeAttribute(SESSION_ATTRIBUTE);
        return Optional.of(profileSetupUrl(authentication));
    }

    /**
     * Вход по отпечатку предлагаем только на телефонах и планшетах. На обычном компьютере
     * (Windows, Linux, ChromeOS) страница настройки не показывается. Без User-Agent или для Mac
     * решение остаётся за страницей, где видно, есть ли сенсорный экран.
     */
    public static boolean isDesktopBrowser(HttpServletRequest request) {
        if ("?1".equals(request.getHeader("Sec-CH-UA-Mobile"))) {
            return false;
        }
        String userAgent = request.getHeader("User-Agent");
        if (userAgent == null || userAgent.isBlank() || MOBILE_USER_AGENT.matcher(userAgent).find()) {
            return false;
        }
        return DESKTOP_USER_AGENT.matcher(userAgent).find();
    }

    /** Открывает предложение с явным согласием на создание ключа после регистрации. */
    public static String profileSetupUrl(Authentication authentication) {
        return "/passkeys/setup";
    }
}
