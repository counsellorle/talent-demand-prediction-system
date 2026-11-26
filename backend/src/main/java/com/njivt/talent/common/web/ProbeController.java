package com.njivt.talent.common.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Map;

/**
 * 存活/就绪探针（T-008）。与 Actuator 探针共存，提供简短路径便于容器健康检查。
 */
@RestController
public class ProbeController {

    @GetMapping("/health")
    public Map<String, String> health() {
        return Collections.singletonMap("status", "UP");
    }

    @GetMapping("/ready")
    public Map<String, String> ready() {
        return Collections.singletonMap("status", "READY");
    }
}
