package com.example.mes.vo;

import lombok.Data;

/**
 * Excel 导入结果统计。
 */
@Data
public class ImportResultVO {

    private int materialInserted;
    private int materialUpdated;
    private int bomInserted;
    private int bomUpdated;
}
