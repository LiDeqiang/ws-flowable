package com.company.wsflowable.contract.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * 统一分页响应，字段与 openapi.yaml 各列表端点的 {total, items} 结构一致。
 */
public class PageResponse<T> {

    private final long total;
    private final List<T> items;

    public PageResponse(long total, List<T> items) {
        this.total = total;
        this.items = items;
    }

    /**
     * 从 Spring Data 分页对象构造，并逐元素映射为契约视图。
     *
     * @param page    Spring Data 分页
     * @param mapper  元素转换器
     * @param <S>     源类型
     * @param <T>     目标视图类型
     * @return 契约分页响应
     */
    public static <S, T> PageResponse<T> of(Page<S> page, Function<S, T> mapper) {
        return new PageResponse<>(page.getTotalElements(),
                page.getContent().stream().map(mapper).collect(java.util.stream.Collectors.toList()));
    }

    public long getTotal() {
        return total;
    }

    public List<T> getItems() {
        return items;
    }
}
