package course.security;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityAndRateLimitTest {
    @Autowired MockMvc mvc;
    @Autowired MeterRegistry metrics;
    final String url = "/api/products";

    @Test
    void publicHealth() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP")).andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void authenticationAndRoles() throws Exception {
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(post(url).with(httpBasic("user", "user123"))).andExpect(status().isForbidden());
        mvc.perform(post(url).with(httpBasic("admin", "admin123"))
                .contentType("application/json").content("{\"name\":\"Java\"}")).andExpect(status().isCreated());
        var counter = metrics.get("catalog.products.created").counter();
        assertEquals(1, counter.count());
        assertTrue(counter.getId().getTags().isEmpty());
    }

    @Test
    void sixthRequestIsBlocked() throws Exception {
        var request = get(url).with(httpBasic("user", "user123")).with(r -> {
            r.setRemoteAddr("192.0.2.1");
            return r;
        });
        for (int i = 0; i < 5; i++) {
            mvc.perform(request).andExpect(status().isOk());
        }
        mvc.perform(request).andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        mvc.perform(get(url).with(httpBasic("user", "user123"))).andExpect(status().isOk());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void windowExpires() {
        var filter = new RateLimitFilter();
        for (int i = 0; i < 5; i++) {
            assertEquals(0, filter.retryAfter("127.0.0.1", 0));
        }
        assertEquals(1, filter.retryAfter("127.0.0.1", 59));
        assertEquals(0, filter.retryAfter("127.0.0.1", 60));
    }
}
