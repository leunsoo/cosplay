package kr.llowa.server.product;

/** 요청은 소문자(separate/included), 상세 응답은 대문자(SEPARATE/INCLUDED, ProductInfo.tsx가 비교하는 값). */
public enum ShippingType {
    SEPARATE, INCLUDED;

    public static ShippingType fromRequest(String value) {
        return switch (value) {
            case "separate" -> SEPARATE;
            case "included" -> INCLUDED;
            default -> throw new IllegalArgumentException(value);
        };
    }
}
