package com.example.mes.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * 接口集成测试：覆盖 Result 结构、分页、BOM 展开、需求计算、参数校验、全局异常与审计日志。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ApiIntegrationTest {

    @Autowired
    private WebApplicationContext wac;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(wac).build();
    }

    @Test
    void resultHasFourFields() throws Exception {
        // 原占位接口 /api/v1/work-orders 已按 ADR-012 删除，改用物料详情校验 Result 四字段
        mvc.perform(get("/api/v1/materials/F-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.data.materialCode").value("F-001"));
    }

    @Test
    void pageMaterials() throws Exception {
        mvc.perform(get("/api/v1/materials").param("page", "1").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(77))
                .andExpect(jsonPath("$.data.records.length()").value(10))
                .andExpect(jsonPath("$.data.records[0].materialCode").value("F-001"));
        mvc.perform(get("/api/v1/materials").param("materialGroup", "M05"))
                .andExpect(jsonPath("$.data.total").value(7));
    }

    @Test
    void materialNotFoundIsBusinessError() throws Exception {
        mvc.perform(get("/api/v1/materials/M99-999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.status").value(false));
    }

    @Test
    void createMaterialValidation() throws Exception {
        String bad = """
                {"materialCode":"X1","materialGroup":"M01","groupName":"面料","materialName":"测试",
                 "baseUom":"米","procurementType":"外购","lossRate":8}
                """;
        mvc.perform(post("/api/v1/materials").contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.status").value(false));
    }

    @Test
    void createAndConflict() throws Exception {
        String ok = """
                {"materialCode":"M01-009","materialGroup":"M01","groupName":"面料","materialName":"测试面料",
                 "specification":"幅宽1.5m","baseUom":"米","procurementType":"外购","lossRate":0.08}
                """;
        mvc.perform(post("/api/v1/materials").contentType(MediaType.APPLICATION_JSON).content(ok))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").exists());
        mvc.perform(post("/api/v1/materials").contentType(MediaType.APPLICATION_JSON).content(ok))
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void cannotDeleteMaterialReferencedByBom() throws Exception {
        mvc.perform(delete("/api/v1/materials/M01-001"))
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void bomTree() throws Exception {
        mvc.perform(get("/api/v1/boms/F-001/tree"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.materialCode").value("F-001"))
                .andExpect(jsonPath("$.data.children.length()").value(15))
                .andExpect(jsonPath("$.data.children[0].materialCode").value("G-001"))
                .andExpect(jsonPath("$.data.children[0].children.length()").value(8));
    }

    @Test
    void requirementsIncludeMultiLevelLoss() throws Exception {
        // M01-001 600D 牛津布：G-001 0.378 + G-002 0.324，半成品损耗 1.02 → (0.378+0.324)*1.02*100 = 71.604
        mvc.perform(get("/api/v1/boms/F-001/requirements").param("quantity", "100"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[?(@.materialCode=='M01-001')].requiredQty").value(71.604));
    }

    @Test
    void requirementsQuantityValidated() throws Exception {
        mvc.perform(get("/api/v1/boms/F-001/requirements").param("quantity", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void unknownRouteReturns404Result() throws Exception {
        mvc.perform(get("/api/v1/not-exists"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void auditAspectPersistsOperationLog() throws Exception {
        mvc.perform(get("/api/v1/materials/M01-001")).andExpect(jsonPath("$.code").value(200));
        mvc.perform(get("/api/v1/monitor/operation-logs").param("size", "5"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].requestUri").value("/api/v1/materials/M01-001"))
                .andExpect(jsonPath("$.data.records[0].success").value(true))
                .andExpect(jsonPath("$.data.records[0].costMs").exists());
    }
}
