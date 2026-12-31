package com.sky.controller;

import com.sky.controller.internal.RetrievalController;
import com.sky.exception.RetrievalBusinessException;
import com.sky.handler.GlobalExceptionHandler;
import com.sky.properties.RagProperties;
import com.sky.rag.retrieval.RetrievalService;
import com.sky.vo.RetrievedChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class RetrievalControllerTest {

    @Mock
    private RetrievalService retrievalService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        RagProperties properties = new RagProperties();
        properties.setInternalToken("secret-token");
        RetrievalController controller = new RetrievalController();
        ReflectionTestUtils.setField(controller, "retrievalService", retrievalService);
        ReflectionTestUtils.setField(controller, "ragProperties", properties);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void search_validTokenReturnsResultWrappedChunks() throws Exception {
        when(retrievalService.search("拆封后还能退吗", 3, "rule")).thenReturn(Collections.singletonList(
                RetrievedChunk.builder().content("已拆封的商品...").sourceId("1").score(0.98).domain("rule")
                        .docTitle("退换货政策").chunkIndex(1).build()));

        mockMvc.perform(post("/internal/retrieval/search")
                        .header("X-Internal-Token", "secret-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"拆封后还能退吗\",\"topK\":3,\"domain\":\"rule\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data[0].sourceId").value("1"))
                .andExpect(jsonPath("$.data[0].domain").value("rule"))
                .andExpect(jsonPath("$.data[0].docTitle").value("退换货政策"))
                .andExpect(jsonPath("$.data[0].chunkIndex").value(1))
                .andExpect(jsonPath("$.data[0].score").value(0.98));
    }

    @Test
    void search_missingOrWrongTokenReturnsResultError() throws Exception {
        mockMvc.perform(post("/internal/retrieval/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"拆封后还能退吗\",\"topK\":3,\"domain\":\"rule\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("内部接口鉴权失败"));
        mockMvc.perform(post("/internal/retrieval/search")
                        .header("X-Internal-Token", "wrong")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"拆封后还能退吗\",\"topK\":3,\"domain\":\"rule\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        verify(retrievalService, never()).search("拆封后还能退吗", 3, "rule");
    }

    @Test
    void search_businessExceptionReturnsResultError() throws Exception {
        when(retrievalService.search("测试", 3, "other"))
                .thenThrow(new RetrievalBusinessException("domain 仅支持 product 或 rule"));

        mockMvc.perform(post("/internal/retrieval/search")
                        .header("X-Internal-Token", "secret-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"测试\",\"topK\":3,\"domain\":\"other\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("domain 仅支持 product 或 rule"));
    }
}
