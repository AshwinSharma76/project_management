package com.example.project_management_backend.feature.live.controller;

import com.example.project_management_backend.feature.live.service.LiveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "Live updates", description = "Tells the client at once when something changed")
@RestController
@RequestMapping("/api/v1/live")
@RequiredArgsConstructor
public class LiveController {

    private final LiveService liveService;

    @Operation(summary = "Stream of server-sent events. 'ready': load your data now. 'change': load the data of this "
            + "resource again. It ends after a few minutes; then open a new one.")
    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(HttpServletResponse response) throws IOException {
        SseEmitter emitter = liveService.open();
        response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noCache().getHeaderValue());
        response.setHeader("X-Accel-Buffering", "no"); // proxies pass every event on at once
        // Before the first event, which another thread sends: two threads must not write the headers at the same time
        response.flushBuffer();
        return emitter;
    }
}
