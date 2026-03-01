package com.example.ragApp.controller;


import com.example.ragApp.dto.BusinessQueryRequest;
import com.example.ragApp.service.RagQueryService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rag")
public class RagController {

    private final RagQueryService ragQueryService;

    public RagController(RagQueryService ragQueryService) {
        this.ragQueryService = ragQueryService;
    }

    @PostMapping("/business-analysis")
    public String analyzeBusiness(@RequestBody BusinessQueryRequest request) {
        return ragQueryService.processBusinessQuery(request);
    }
}

