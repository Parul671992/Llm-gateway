package com.parul.llmgateway;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestAttribute;
import com.parul.llmgateway.tenant.ApiKeyAuthFilter;
import com.parul.llmgateway.requestlog.RequestLogService;

@RestController
@RequestMapping("/v1")
public class AskController {

    private final AskService askService;
    private final RequestLogService requestLogService;

    public AskController(AskService askService, RequestLogService requestLogService) {
        this.askService = askService;
        this.requestLogService = requestLogService;
}

    @PostMapping("/ask")
    public AskResponse ask(@RequestAttribute(ApiKeyAuthFilter.TENANT_ID_ATTRIBUTE) Long tenantId,
                           @Valid @RequestBody AskRequest request) {
        long start = System.currentTimeMillis();
        AskService.AskResult result = askService.ask(tenantId, request.question());
        long timeTakenMs = System.currentTimeMillis() - start;
        requestLogService.record(tenantId, result.source(), timeTakenMs);
        return new AskResponse(request.question(), result.answer(), result.source(), timeTakenMs);
    }

    public record AskResponse(String question, String answer, String source, long timeTakenMs) {}
}