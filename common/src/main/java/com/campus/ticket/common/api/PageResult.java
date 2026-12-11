package com.campus.ticket.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * 统一分页结构，避免直接向前端暴露 MyBatis-Plus 的 IPage。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private long total;
    private long page;
    private long size;
    private List<T> records;

    public static <T> PageResult<T> of(long total, long page, long size, List<T> records) {
        return new PageResult<>(total, page, size, records == null ? Collections.emptyList() : records);
    }

    public static <T> PageResult<T> empty(long page, long size) {
        return new PageResult<>(0L, page, size, Collections.emptyList());
    }
}
