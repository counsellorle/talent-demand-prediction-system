package com.njivt.talent.common.log;

import com.njivt.talent.common.config.AppProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;

/**
 * 每个请求注入/透传 traceId（T-006）。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceFilter implements Filter {
    private final AppProperties props;

    public TraceFilter(AppProperties props) {
        this.props = props;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest http = (HttpServletRequest) request;
        String incoming = http.getHeader(props.getTrace().getHeaderName());
        String traceId = (incoming == null || incoming.trim().isEmpty())
                ? UUID.randomUUID().toString().replace("-", "")
                : incoming;
        TraceContext.set(traceId);
        if (response instanceof HttpServletResponse) {
            ((HttpServletResponse) response).setHeader(props.getTrace().getHeaderName(), traceId);
        }
        try {
            chain.doFilter(request, response);
        } finally {
            TraceContext.clear();
        }
    }
}
