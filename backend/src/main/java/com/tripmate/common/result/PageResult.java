package com.tripmate.common.result;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 通用分页结果
 *
 * <p>对外只暴露一层稳定结构：当前页数据 + 总条数 + 页码 + 页大小。
 * 不暴露 MyBatis-Plus 的 {@code IPage}，避免 ORM 类型泄漏到接口层。</p>
 *
 * @param <T> 列表元素类型
 */
@Data
@AllArgsConstructor
public class PageResult<T> {

    /** 当前页数据 */
    private List<T> list;

    /** 总条数（用于前端计算总页数） */
    private long total;

    /** 当前页码，从 1 开始 */
    private int page;

    /** 每页条数 */
    private int size;
}
