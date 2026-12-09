package com.muqiu.managentcenter.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 校验公共枚举与异常清单、生成代码及旧编码约束一致，不需要数据库。 */
class PublicCatalogTest {
    /** 仓库内权威清单。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static Path catalogDir() {
        for (Path candidate : List.of(Path.of("..", "tools", "contracts", "catalog"),
                Path.of("tools", "contracts", "catalog"), Path.of("..", "..", "tools", "contracts", "catalog"))) {
            if (Files.isDirectory(candidate)) return candidate;
        }
        throw new IllegalStateException("tools/contracts/catalog not found");
    }

    private static JsonNode read(String name) throws Exception {
        return MAPPER.readTree(Files.readString(catalogDir().resolve(name)));
    }

    @Test
    void enumCodesAreUniqueAndMatchGeneratedTypes() throws Exception {
        JsonNode domains = read("enums.json").path("domains");
        domains.fieldNames().forEachRemaining(domain -> {
            JsonNode items = domains.path(domain);
            for (JsonNode item : items) {
                String name = item.path("name").asText();
                Set<Integer> codes = new HashSet<>();
                Set<String> symbols = new HashSet<>();
                List<Integer> expected = new ArrayList<>();
                for (JsonNode value : item.path("values")) {
                    assertTrue(codes.add(value.path("code").asInt()), "duplicate code in " + name);
                    assertTrue(symbols.add(value.path("symbol").asText()), "duplicate symbol in " + name);
                    expected.add(value.path("code").asInt());
                }
                try {
                    Class<?> type = Class.forName("com.muqiu.managentcenter.common.enums." + domain + "." + name);
                    Method code = type.getMethod("code");
                    List<Integer> actual = new ArrayList<>();
                    for (Object constant : type.getEnumConstants()) actual.add((Integer) code.invoke(constant));
                    assertEquals(expected, actual, "generated enum mismatch: " + name);
                } catch (ReflectiveOperationException failure) {
                    throw new AssertionError("generated enum missing: " + domain + "." + name, failure);
                }
            }
        });
    }

    @Test
    void errorCodesAreUniqueAndMatchGeneratedEnum() throws Exception {
        JsonNode errors = read("errors.json").path("errors");
        Set<Integer> codes = new HashSet<>();
        Set<String> symbols = new HashSet<>();
        for (JsonNode error : errors) {
            assertTrue(codes.add(error.path("code").asInt()), "duplicate error code");
            assertTrue(symbols.add(error.path("symbol").asText()), "duplicate error symbol");
        }
        assertEquals(errors.size(), ErrorCode.values().length, "ErrorCode count mismatch");
        for (ErrorCode value : ErrorCode.values()) {
            assertTrue(symbols.contains(value.name()), "unexpected generated error " + value.name());
        }
        assertEquals(40903, ErrorCode.ROLE_IN_USE.code());
        assertEquals(40914, ErrorCode.FINANCE_TARGET_DISABLED.code());
        assertEquals(8, com.muqiu.managentcenter.common.enums.system.OperationType.EXPORT.code());
        assertTrue(ErrorCode.INTERNAL_ERROR.code() == 50000);
    }

    @Test
    void resultAndResponseSuccessCodesStaySeparate() {
        assertEquals(1, com.muqiu.managentcenter.common.enums.system.LogResult.SUCCESS.code());
        assertEquals(0, ApiResponse.success(null).code());
    }
}
