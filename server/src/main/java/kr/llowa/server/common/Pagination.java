package kr.llowa.server.common;

import org.springframework.data.domain.Page;

/** 프론트 PaginationDTOSchema. currentPage는 요청과 같은 1부터 시작하는 번호. */
public record Pagination(int currentPage, int totalPages, long totalElements, int pageSize, boolean hasNext,
        boolean hasPrevious) {

    public static Pagination of(Page<?> page) {
        return new Pagination(page.getNumber() + 1, page.getTotalPages(), page.getTotalElements(), page.getSize(),
                page.hasNext(), page.hasPrevious());
    }
}
