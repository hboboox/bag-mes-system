package com.example.mes.vo;

import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 分页结果，作为 Result&lt;PageVO&lt;T&gt;&gt; 的 data。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageVO<T> {

    private long page;
    private long size;
    private long total;
    private List<T> records;

    public static <T> PageVO<T> of(IPage<T> page) {
        return new PageVO<>(page.getCurrent(), page.getSize(), page.getTotal(), page.getRecords());
    }
}
