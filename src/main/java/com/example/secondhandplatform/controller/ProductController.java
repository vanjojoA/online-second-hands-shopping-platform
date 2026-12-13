package com.example.secondhandplatform.controller;

import com.example.secondhandplatform.common.Result;
import com.example.secondhandplatform.entity.Product;
import com.example.secondhandplatform.mapper.ProductMapper;
import com.example.secondhandplatform.mapper.UserMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.math.BigDecimal;
import java.util.List;
import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/product")
public class ProductController {

    @Autowired
    private ProductMapper productMapper;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired private UserMapper userMapper;

    // Spring Boot 4 用的是 Jackson 3，自动配置的 Bean 是 tools.jackson.databind.json.JsonMapper
    // （Jackson 2 的 com.fasterxml.jackson.databind.ObjectMapper 在 Boot 4 里不在编译类路径上）
    @Autowired
    private JsonMapper jsonMapper;

    /**
     * 商品数据发生变化（发布 / 改状态）后，清掉所有分页的商品列表缓存。
     * 注意用 SCAN 而不是 KEYS：KEYS 会一次性阻塞 Redis，SCAN 是游标式增量遍历。
     */
    private void clearProductListCache() {
        int count = com.example.secondhandplatform.utils.ProductCacheUtils.clearListCache(redisTemplate);
        System.out.println("====== 商品数据变更，已清除 " + count + " 个列表缓存 ======");
    }

    private static boolean validOptions(Long category, Integer condition, String location) {
        return (category == null || category >= 1 && category <= 8)
                && (condition == null || condition >= 1 && condition <= 5)
                && (location == null || location.length() <= 40);
    }

    private static String validateProduct(Product product) {
        if (!validOptions(product.getCategoryId(), product.getConditionLevel(), product.getTradeLocation())) {
            return "请检查分类、成色和面交地点（最多40字）";
        }
        Double price = product.getPrice();
        if (price == null || !Double.isFinite(price) || price <= 0 || price > 99999
                || BigDecimal.valueOf(price).stripTrailingZeros().scale() > 2) {
            return "售价应在0.01至99999元之间，最多两位小数";
        }
        BigDecimal original = product.getOriginalPrice();
        if (original != null && (original.compareTo(BigDecimal.valueOf(price)) < 0
                || original.compareTo(new BigDecimal("99999999.99")) > 0 || original.stripTrailingZeros().scale() > 2)) {
            return "原价不能低于售价，最多两位小数且不超过99999999.99元";
        }
        return null;
    }

    @PostMapping("/publish")
    public Result<?> publishProduct(@RequestBody Product product, HttpServletRequest request) {
        // 核心：从拦截器存入的 request 中取出 userId
        Long userId = (Long) request.getAttribute("userId");

        if (userId == null) {
            return Result.error("发布失败：无法获取用户信息！");
        }

        // 绑定发布者ID，新发布的商品先进入待审核状态（0），审核通过后才会展示
        String error = validateProduct(product);
        if (error != null) return Result.error(error);
        product.setUserId(userId);
        product.setStatus(0);

        productMapper.insert(product);
        return Result.success("发布成功！商品已提交审核，审核通过后会出现在集市列表。");
    }

    /**
     * 修改我发布的商品：修改后重新进入待审核状态
     */
    @PutMapping("/update/{id}")
    public Result<?> updateProduct(@PathVariable Long id, @RequestBody Map<String, Object> fields, HttpServletRequest request) {
        Product update = jsonMapper.convertValue(fields, Product.class);
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) {
            return Result.error("操作失败：用户未登录");
        }

        Product dbProduct = productMapper.selectById(id);
        if (dbProduct == null) {
            return Result.error("操作失败：商品不存在");
        }
        if (!dbProduct.getUserId().equals(userId)) {
            return Result.error("操作失败：只能修改自己发布的商品");
        }

        if (update.getTitle() != null && !update.getTitle().trim().isEmpty()) {
            dbProduct.setTitle(update.getTitle().trim());
        }
        if (update.getPrice() != null) {
            dbProduct.setPrice(update.getPrice());
        }
        if (update.getDescription() != null) {
            dbProduct.setDescription(update.getDescription());
        }
        if (update.getImageUrls() != null) {
            dbProduct.setImageUrls(update.getImageUrls());
        }

        // 旧客户端省略字段时保留原值，显式 null 允许清空可选项。
        if (fields.containsKey("categoryId")) dbProduct.setCategoryId(update.getCategoryId());
        if (fields.containsKey("conditionLevel")) dbProduct.setConditionLevel(update.getConditionLevel());
        if (fields.containsKey("originalPrice")) dbProduct.setOriginalPrice(update.getOriginalPrice());
        if (fields.containsKey("tradeLocation")) dbProduct.setTradeLocation(update.getTradeLocation());
        String error = validateProduct(dbProduct);
        if (error != null) return Result.error(error);
        productMapper.update(null, new UpdateWrapper<Product>().eq("id", id).eq("user_id", userId)
                .set("title", dbProduct.getTitle()).set("price", dbProduct.getPrice())
                .set("description", dbProduct.getDescription()).set("image_urls", dbProduct.getImageUrls())
                .set("category_id", dbProduct.getCategoryId()).set("condition_level", dbProduct.getConditionLevel())
                .set("original_price", dbProduct.getOriginalPrice()).set("trade_location", dbProduct.getTradeLocation())
                .set("status", 0));
        clearProductListCache();

        return Result.success("修改成功！商品已提交重新审核。");
    }

    @GetMapping("/list")
    public Result<?> getProductList(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Integer conditionLevel,
            @RequestParam(defaultValue = "") String tradeLocation,
            @RequestParam(defaultValue = "latest") String sort,
            @RequestParam(required = false) Double minPrice,
            @RequestParam(required = false) Double maxPrice,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size
    ) {
        keyword = keyword == null ? "" : keyword.trim();
        tradeLocation = tradeLocation.trim();
        if (!validOptions(categoryId, conditionLevel, tradeLocation) || keyword.length() > 100
                || !List.of("latest", "priceAsc", "priceDesc").contains(sort)
                || page < 1 || size < 1 || size > 100
                || minPrice != null && (!Double.isFinite(minPrice) || minPrice < 0)
                || maxPrice != null && (!Double.isFinite(maxPrice) || maxPrice < 0)
                || minPrice != null && maxPrice != null && minPrice > maxPrice) {
            return Result.error("请检查筛选条件、价格区间和分页参数");
        }
        String key = "product:list:v2:" + jsonMapper.writeValueAsString(new Object[]{
                page, size, keyword, categoryId, conditionLevel, tradeLocation, minPrice, maxPrice, sort});
        try {
            String cached = redisTemplate.opsForValue().get(key);
            if (cached != null) return Result.success(jsonMapper.readValue(cached, Map.class));
        } catch (RuntimeException ignored) {
            // 缓存不可用或版本不兼容时直接查库
        }
        QueryWrapper<Product> query = new QueryWrapper<Product>().eq("status", 1)
                .like(!keyword.isEmpty(), "title", keyword)
                .eq(categoryId != null, "category_id", categoryId)
                .eq(conditionLevel != null, "condition_level", conditionLevel)
                .like(!tradeLocation.isEmpty(), "trade_location", tradeLocation)
                .ge(minPrice != null, "price", minPrice).le(maxPrice != null, "price", maxPrice);
        if (sort.equals("priceAsc")) query.orderByAsc("price");
        if (sort.equals("priceDesc")) query.orderByDesc("price");
        query.orderByDesc("create_time", "id");
        Page<Product> result = productMapper.selectPage(new Page<>(page, size), query);
        try {
            redisTemplate.opsForValue().set(key, jsonMapper.writeValueAsString(result), Duration.ofMinutes(5));
        } catch (RuntimeException ignored) {
            // 返回数据库结果
        }
        return Result.success(result);
    }

    @PutMapping("/updateStatus/{id}")
    public Result<?> updateProductStatus(@PathVariable("id") Long id, HttpServletRequest request) {
        // 1. 从拦截器中获取当前登录的 userId
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) {
            return Result.error("操作失败：用户未登录");
        }

        // 2. 根据商品 ID 去数据库里查这件商品
        Product dbProduct = productMapper.selectById(id);

        // 3. 判断商品是否存在
        if (dbProduct == null) {
            return Result.error("操作失败：商品不存在");
        }

        // 4. 核心防越权逻辑：判断当前登录的用户，是不是这件商品的发布者
        if (!dbProduct.getUserId().equals(userId)) {
            return Result.error("操作失败：你没有权限修改别人的商品状态！");
        }

        // 5. 校验通过，修改状态为 2（已售出），并记录成交时间（统计交易额用）
        dbProduct.setStatus(2);
        dbProduct.setSoldTime(java.time.LocalDateTime.now());
        productMapper.updateById(dbProduct);
        // 商品状态变了（已售出，不再出现在在售列表里），同样要清掉列表缓存
        clearProductListCache();

        return Result.success("商品已成功标记为售出！");
    }

    @GetMapping("/detail/{id}")
    public Result<?> getProductDetail(@PathVariable Long id) {
        // 1. 查商品
        Product product = productMapper.selectById(id);
        if (product == null) {
            return Result.error("商品不存在或已被删除");
        }

        // 2. 查卖家信息
        com.example.secondhandplatform.entity.User seller = userMapper.selectById(product.getUserId());

        // 3. 脱敏，隐藏卖家密码
        if (seller != null) {
            seller.setPassword(null);
        }

        // 4. 包装返回结果（包含商品和卖家信息）
        java.util.Map<String, Object> resultMap = new java.util.HashMap<>();
        resultMap.put("product", product);
        resultMap.put("seller", seller);

        return Result.success(resultMap);
    }

    @GetMapping("/my")
    public Result<?> getMyProducts(HttpServletRequest request) {
        // 1. 从拦截器里拿到当前用户的 userId
        Long userId = (Long) request.getAttribute("userId");
        if (userId == null) {
            return Result.error("获取失败：未登录");
        }

        // 2. 去数据库里查，条件是 user_id 等于当前登录人，按时间倒序
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Product> queryWrapper =
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        queryWrapper.eq("user_id", userId).orderByDesc("create_time");

        // 3. 返回列表（个人中心的商品不需要分页，因为一个人发不了几千条）
        java.util.List<Product> list = productMapper.selectList(queryWrapper);

        return Result.success(list);
    }
}