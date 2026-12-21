package com.library.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.library.entity.SysUser;
import com.library.entity.enums.Role;
import com.library.repository.SysUserRepository;
import com.library.security.JwtAuthenticationFilter;
import com.library.security.JwtService;
import com.library.security.RestAccessDeniedHandler;
import com.library.security.RestAuthenticationEntryPoint;
import com.library.config.SecurityConfig;
import com.library.service.AuthService;
import com.library.service.BookService;
import com.library.service.BorrowService;
import com.library.service.CategoryService;
import com.library.service.FineService;
import com.library.service.ReaderService;
import com.library.service.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Role-matrix coverage for every documented endpoint (docs/API.md §9). Uses the
 * real security filter chain and a real JWT signer with mocked services so each
 * request exercises authentication, method security and the response envelope.
 */
@WebMvcTest(controllers = {
        AuthController.class,
        BookController.class,
        CategoryController.class,
        BorrowController.class,
        ReaderController.class,
        FineController.class,
        ReportController.class
})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        SecurityMatrixTest.JwtTestConfig.class
})
class SecurityMatrixTest {

    private static final String PUBLIC = "PUBLIC";
    private static final Set<String> ANY = Set.of("READER", "LIBRARIAN", "ADMIN");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private BookService bookService;
    @MockitoBean
    private CategoryService categoryService;
    @MockitoBean
    private BorrowService borrowService;
    @MockitoBean
    private ReaderService readerService;
    @MockitoBean
    private FineService fineService;
    @MockitoBean
    private ReportService reportService;
    @MockitoBean
    private SysUserRepository sysUserRepository;

    @TestConfiguration
    static class JwtTestConfig {
        @Bean
        JwtService jwtService() {
            return new JwtService("test-only-jwt-secret-that-is-long-enough-for-hs256", 3600);
        }
    }

    record Endpoint(String name, HttpMethod method, String path, String body,
                    Set<String> allowed, int successStatus) {
    }

    private static List<Endpoint> endpoints() {
        return List.of(
                new Endpoint("auth.login", HttpMethod.POST, "/api/v1/auth/login",
                        "{\"username\":\"librarian01\",\"password\":\"str0ngPassword!\"}",
                        Set.of(PUBLIC), 200),
                new Endpoint("auth.register", HttpMethod.POST, "/api/v1/auth/register",
                        "{\"username\":\"newreader\",\"password\":\"str0ngPassword!\",\"name\":\"New Reader\"}",
                        Set.of(PUBLIC), 201),
                new Endpoint("auth.me", HttpMethod.GET, "/api/v1/auth/me", null, ANY, 200),
                new Endpoint("books.search", HttpMethod.GET, "/api/v1/books", null, ANY, 200),
                new Endpoint("books.searchStatusStaff", HttpMethod.GET, "/api/v1/books?status=1", null,
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("books.get", HttpMethod.GET, "/api/v1/books/101", null, ANY, 200),
                new Endpoint("books.create", HttpMethod.POST, "/api/v1/books",
                        "{\"isbn\":\"978-7-111-12345-6\",\"title\":\"Clean Code\",\"author\":\"Robert C. Martin\","
                                + "\"categoryId\":3,\"totalStock\":5}",
                        Set.of("LIBRARIAN", "ADMIN"), 201),
                new Endpoint("books.update", HttpMethod.PUT, "/api/v1/books/101",
                        "{\"title\":\"Clean Code\"}",
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("books.delete", HttpMethod.DELETE, "/api/v1/books/101", null,
                        Set.of("ADMIN"), 200),
                new Endpoint("categories.tree", HttpMethod.GET, "/api/v1/categories", null, ANY, 200),
                new Endpoint("categories.create", HttpMethod.POST, "/api/v1/categories",
                        "{\"name\":\"New category\",\"code\":\"NEW\"}",
                        Set.of("LIBRARIAN", "ADMIN"), 201),
                new Endpoint("categories.update", HttpMethod.PUT, "/api/v1/categories/1",
                        "{\"name\":\"Renamed\"}",
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("categories.delete", HttpMethod.DELETE, "/api/v1/categories/1", null,
                        Set.of("ADMIN"), 200),
                new Endpoint("borrows.create", HttpMethod.POST, "/api/v1/borrows",
                        "{\"readerId\":1,\"bookId\":101}",
                        Set.of("LIBRARIAN", "ADMIN"), 201),
                new Endpoint("borrows.return", HttpMethod.PUT, "/api/v1/borrows/1/return",
                        "{}",
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("borrows.renew", HttpMethod.PUT, "/api/v1/borrows/1/renew", null,
                        ANY, 200),
                new Endpoint("borrows.my", HttpMethod.GET, "/api/v1/borrows/my", null,
                        Set.of("READER"), 200),
                new Endpoint("borrows.list", HttpMethod.GET, "/api/v1/borrows", null,
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("borrows.overdue", HttpMethod.GET, "/api/v1/borrows/overdue", null,
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("readers.search", HttpMethod.GET, "/api/v1/readers", null,
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("readers.get", HttpMethod.GET, "/api/v1/readers/1", null,
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("readers.update", HttpMethod.PUT, "/api/v1/readers/1",
                        "{\"name\":\"Zhang San\"}",
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("readers.status", HttpMethod.PUT, "/api/v1/readers/1/status",
                        "{\"status\":0}",
                        Set.of("ADMIN"), 200),
                new Endpoint("fines.my", HttpMethod.GET, "/api/v1/fines/my", null,
                        Set.of("READER"), 200),
                new Endpoint("fines.list", HttpMethod.GET, "/api/v1/fines", null,
                        Set.of("LIBRARIAN", "ADMIN"), 200),
                new Endpoint("reports.summary", HttpMethod.GET, "/api/v1/reports/summary", null,
                        Set.of("LIBRARIAN", "ADMIN"), 200)
        );
    }

    @Test
    void everyEndpointEnforcesItsDocumentedRoleMatrix() throws Exception {
        List<Endpoint> endpoints = endpoints();
        assertEquals(26, endpoints.size(), "25 documented endpoints plus the staff-only status filter variant");
        for (Endpoint endpoint : endpoints) {
            // Anonymous
            if (endpoint.allowed().contains(PUBLIC)) {
                assertStatus(endpoint, null, endpoint.successStatus());
            } else {
                assertStatus(endpoint, null, 401);
            }
            // READER / LIBRARIAN / ADMIN
            for (Role role : Role.values()) {
                if (endpoint.allowed().contains(PUBLIC) || endpoint.allowed().contains(role.name())) {
                    assertStatus(endpoint, role, endpoint.successStatus());
                } else {
                    assertStatus(endpoint, role, 403);
                }
            }
        }
    }

    private void assertStatus(Endpoint endpoint, Role role, int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = request(endpoint);
        if (role != null) {
            request.header("Authorization", "Bearer " + tokenFor(role));
        }
        MvcResult result = mockMvc.perform(request).andReturn();
        String context = endpoint.name() + " as " + (role == null ? "anonymous" : role);
        assertEquals(expectedStatus, result.getResponse().getStatus(), context + " body=" + body(result));
        if (expectedStatus >= 200 && expectedStatus < 300) {
            Map<?, ?> envelope = parse(result);
            assertEquals(0, ((Number) envelope.get("code")).intValue(), context);
            assertEquals("OK", envelope.get("message"), context);
            assertTrue(envelope.containsKey("data"), context + " must include data");
        } else if (expectedStatus == 401) {
            assertEquals(40100, ((Number) parse(result).get("code")).intValue(), context);
        } else if (expectedStatus == 403) {
            assertEquals(40300, ((Number) parse(result).get("code")).intValue(), context);
        }
    }

    @Test
    void readerCatalogueSearchIsForcedOnShelfAndStaffCanFilter() throws Exception {
        mockMvc.perform(get("/api/v1/books").header("Authorization", "Bearer " + tokenFor(Role.READER)))
                .andExpect(status().isOk());
        verify(bookService).search(eq(null), eq(null), eq(null), eq(1), eq(1), eq(10), eq("createdAt,desc"));

        mockMvc.perform(get("/api/v1/books?status=0").header("Authorization", "Bearer " + tokenFor(Role.LIBRARIAN)))
                .andExpect(status().isOk());
        verify(bookService).search(eq(null), eq(null), eq(null), eq(0), eq(1), eq(10), eq("createdAt,desc"));
    }

    @Test
    void validationFailuresReturn40001WithEnvelope() throws Exception {
        String token = "Bearer " + tokenFor(Role.LIBRARIAN);

        mockMvc.perform(post("/api/v1/books")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isbn\":\"\",\"title\":\"\",\"author\":\"\",\"totalStock\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001))
                .andExpect(jsonPath("$.data").doesNotExist());

        mockMvc.perform(post("/api/v1/borrows")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"readerId\":1,\"bookId\":101,\"loanDays\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        mockMvc.perform(get("/api/v1/books?page=0")
                        .header("Authorization", "Bearer " + tokenFor(Role.READER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));

        mockMvc.perform(get("/api/v1/books?size=101")
                        .header("Authorization", "Bearer " + tokenFor(Role.READER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void clientContentErrorsUseExpectedStatusesAndCodes() throws Exception {
        String token = "Bearer " + tokenFor(Role.LIBRARIAN);

        mockMvc.perform(post("/api/v1/books")
                        .header("Authorization", token)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("not json"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value(41500));

        mockMvc.perform(get("/api/v1/books")
                        .header("Authorization", token)
                        .accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.code").value(40600));

        mockMvc.perform(post("/api/v1/books")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not valid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001));
    }

    @Test
    void missingTamperedAndExpiredTokensAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));

        String valid = tokenFor(Role.READER);
        String tampered = valid.substring(0, valid.length() - 2) + "xx";
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));

        JwtService expiredSigner = new JwtService("test-only-jwt-secret-that-is-long-enough-for-hs256", -10);
        SysUser reader = user(Role.READER);
        String expired = expiredSigner.generate(reader);
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));

        SysUser disabled = user(Role.READER);
        disabled.setStatus(0);
        when(sysUserRepository.findById(disabled.getId())).thenReturn(Optional.of(disabled));
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + jwtService.generate(disabled)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100));
    }

    private MockHttpServletRequestBuilder request(Endpoint endpoint) {
        MockHttpServletRequestBuilder builder;
        if (HttpMethod.GET.equals(endpoint.method())) {
            builder = get(endpoint.path());
        } else if (HttpMethod.POST.equals(endpoint.method())) {
            builder = post(endpoint.path());
        } else if (HttpMethod.PUT.equals(endpoint.method())) {
            builder = put(endpoint.path());
        } else if (HttpMethod.DELETE.equals(endpoint.method())) {
            builder = delete(endpoint.path());
        } else {
            throw new IllegalArgumentException("Unsupported method " + endpoint.method());
        }
        if (endpoint.body() != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(endpoint.body());
        }
        return builder;
    }

    private String tokenFor(Role role) {
        SysUser user = user(role);
        when(sysUserRepository.findById(user.getId())).thenReturn(Optional.of(user));
        return jwtService.generate(user);
    }

    private SysUser user(Role role) {
        SysUser user = new SysUser();
        user.setId(1000L + role.ordinal());
        user.setUsername(role.name().toLowerCase());
        user.setPasswordHash("not-used");
        user.setRole(role);
        user.setStatus(1);
        return user;
    }

    private String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    private Map<?, ?> parse(MvcResult result) throws Exception {
        return objectMapper.readValue(body(result), Map.class);
    }
}
