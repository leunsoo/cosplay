package kr.llowa.server.common;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

/**
 * 프론트는 상품 설명(에디터 HTML)을 dangerouslySetInnerHTML로 그대로 렌더링한다.
 * 저장 전에 허용 목록 밖의 태그·속성(script, onerror, javascript: 링크 등)을 제거해 저장형 XSS를 막는다.
 */
public final class HtmlSanitizer {

    private static final Safelist SAFELIST = Safelist.relaxed()
            .addTags("s", "mark", "hr")
            .addProtocols("img", "src", "https", "http")
            .addProtocols("a", "href", "https", "http", "mailto");

    private HtmlSanitizer() {
    }

    public static String sanitize(String html) {
        if (html == null) {
            return null;
        }
        Document.OutputSettings settings = new Document.OutputSettings().prettyPrint(false);
        return Jsoup.clean(html, "", SAFELIST, settings);
    }
}
