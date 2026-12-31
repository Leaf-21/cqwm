package com.sky.controller.internal;

import com.sky.exception.InternalAuthException;
import com.sky.exception.RetrievalBusinessException;
import com.sky.properties.RagProperties;
import com.sky.result.Result;
import com.sky.dto.RetrievalRequest;
import com.sky.rag.retrieval.RetrievalService;
import com.sky.vo.RetrievedChunk;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * 内部检索接口（供 RAG/Agent 内部调用；X-Internal-Token 校验）
 */
@RestController
@RequestMapping("/internal/retrieval")
@Api(tags = "内部检索接口")
@Slf4j
public class RetrievalController {

    @Autowired
    private RetrievalService retrievalService;

    @Autowired
    private RagProperties ragProperties;

    @PostMapping("/search")
    @ApiOperation("混合检索（dense + BM25 + RRF）")
    public Result<List<RetrievedChunk>> search(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody RetrievalRequest request) {
        verifyInternalToken(token);
        if (request == null) {
            throw new RetrievalBusinessException("检索请求不能为空");
        }
        List<RetrievedChunk> chunks = retrievalService.search(request.getQuery(), request.getTopK(), request.getDomain());
        log.debug("内部检索：domain={}, topK={}, query={}, hits={}", request.getDomain(), request.getTopK(),
                request.getQuery(), chunks == null ? 0 : chunks.size());
        return Result.success(chunks);
    }

    private void verifyInternalToken(String token) {
        String expected = ragProperties == null ? null : ragProperties.getInternalToken();
        if (token == null || expected == null
                || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8))) {
            throw new InternalAuthException("内部接口鉴权失败");
        }
    }
}
