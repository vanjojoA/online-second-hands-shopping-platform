package com.example.secondhandplatform;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.secondhandplatform.config.MybatisPlusConfig;
import com.example.secondhandplatform.controller.ProductController;
import com.example.secondhandplatform.entity.Product;
import com.example.secondhandplatform.mapper.ProductMapper;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.util.HashMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ProductDiscoveryTest {
    @Test
    void invalidFilters() {
        var api = new ProductController();
        assertEquals(500, api.getProductList("", null, null, "", "latest", 20., 10., 1, 8).getCode());
        assertEquals(500, api.getProductList("", 9L, null, "", "latest", null, null, 1, 8).getCode());
        assertEquals(500, api.getProductList("", null, null, "", "unknown", null, null, 1, 8).getCode());
    }

    // Only run against an empty, disposable local test schema.
    @Test
    @EnabledIfEnvironmentVariable(named="CATALOG_TEST_PORT", matches="[0-9]+")
    void migrateAndBrowse() throws Exception {
        var ds = new UnpooledDataSource("com.mysql.cj.jdbc.Driver",
                "jdbc:mysql://127.0.0.1:" + System.getenv("CATALOG_TEST_PORT") + "/catalog_test",
                "catalog_test", System.getenv("CATALOG_TEST_PASSWORD"));
        try (var conn = ds.getConnection(); var sql = conn.createStatement()) {
            sql.execute("CREATE TABLE product(id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT, title VARCHAR(100), price DECIMAL(10,2), description TEXT, image_urls TEXT, status INT, sold_time DATETIME, create_time DATETIME DEFAULT CURRENT_TIMESTAMP)");
            sql.execute("INSERT INTO product(title,price,status) VALUES ('old',10,1)");
        }
        var flyway = Flyway.configure().dataSource(ds).baselineOnMigrate(true).load();
        assertEquals(1, flyway.migrate().migrationsExecuted);
        assertEquals(0, flyway.migrate().migrationsExecuted);
        var config = new MybatisConfiguration();
        config.setEnvironment(new Environment("local", new JdbcTransactionFactory(), ds));
        config.addInterceptor(new MybatisPlusConfig().mybatisPlusInterceptor());
        config.addMapper(ProductMapper.class);
        try (var session = new MybatisSqlSessionFactoryBuilder().build(config).openSession()) {
            var mapper = session.getMapper(ProductMapper.class);
            assertNull(mapper.selectById(1L).getCategoryId());
            var api = new ProductController();
            ReflectionTestUtils.setField(api, "productMapper", mapper);
            ReflectionTestUtils.setField(api, "jsonMapper", JsonMapper.builder().build());
            ReflectionTestUtils.setField(api, "redisTemplate", mock(StringRedisTemplate.class));
            var req = new MockHttpServletRequest();
            req.setAttribute("userId", 4L);
            for (double price : new double[]{60, 30, 5}) {
                var p = new Product();
                p.setTitle("Java book"); p.setPrice(price); p.setCategoryId(1L);
                p.setTradeLocation("library"); p.setConditionLevel(2); p.setOriginalPrice(BigDecimal.TEN);
                if (price > 10) assertEquals(500, api.publishProduct(p, req).getCode());
                p.setOriginalPrice(BigDecimal.valueOf(90));
                assertEquals(200, api.publishProduct(p, req).getCode());
                assertEquals(0, p.getStatus());
                p.setStatus(1); mapper.updateById(p);
            }
            for (var order : new String[]{"priceAsc", "priceDesc"}) {
                var page = (Page<?>) api.getProductList("Java", 1L, 2, "lib", order, 20., 60., 1, 1).getData();
                assertEquals(2, page.getTotal());
                assertEquals(order.equals("priceAsc") ? 30. : 60., ((Product)page.getRecords().get(0)).getPrice());
            }
            var patch = new HashMap<String,Object>();
            patch.put("originalPrice", null); patch.put("tradeLocation", null);
            assertEquals(200, api.updateProduct(2L, patch, req).getCode());
            var edited = mapper.selectById(2L);
            assertNull(edited.getOriginalPrice()); assertNull(edited.getTradeLocation());
            assertEquals(1L, edited.getCategoryId()); assertEquals(0, edited.getStatus());
        }
    }
}
