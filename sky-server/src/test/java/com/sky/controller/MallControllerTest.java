package com.sky.controller;

import com.sky.controller.admin.ProductController;
import com.sky.controller.user.OrderController;
import com.sky.dto.ProductDTO;
import com.sky.entity.OrderDetail;
import com.sky.exception.ProductBusinessException;
import com.sky.handler.GlobalExceptionHandler;
import com.sky.service.OrderService;
import com.sky.service.ProductService;
import com.sky.vo.OrderVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MallControllerTest {

    @Mock
    private ProductService productService;
    @Mock
    private OrderService orderService;

    private MockMvc productMvc;
    private MockMvc orderMvc;

    @BeforeEach
    void setUp() {
        ProductController productController = new ProductController();
        ReflectionTestUtils.setField(productController, "productService", productService);
        productMvc = MockMvcBuilders.standaloneSetup(productController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        OrderController orderController = new OrderController();
        ReflectionTestUtils.setField(orderController, "orderService", orderService);
        orderMvc = MockMvcBuilders.standaloneSetup(orderController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void adminCreateProduct_returnsResultWithSpuId() throws Exception {
        when(productService.save(any(ProductDTO.class))).thenReturn(21L);

        productMvc.perform(post("/admin/product")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"测试商品\",\"categoryId\":1,\"price\":49.90,\"status\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data").value(21));
    }

    @Test
    void adminCreateProduct_businessExceptionReturnsResultError() throws Exception {
        when(productService.save(any(ProductDTO.class)))
                .thenThrow(new ProductBusinessException("商品名称不能为空"));

        productMvc.perform(post("/admin/product")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value("商品名称不能为空"));
    }

    @Test
    void userOrderDetail_returnsProductNameAndSkuIdWithoutDishFields() throws Exception {
        OrderVO vo = new OrderVO();
        vo.setId(100L);
        vo.setNumber("20250101001");
        vo.setOrderItems("敏感肌修护保湿面霜 50ml({\"规格\":\"50ml\"}) x1");
        vo.setOrderDetailList(Collections.singletonList(OrderDetail.builder()
                .orderId(100L).productId(1L).skuId(1001L).productName("敏感肌修护保湿面霜 50ml")
                .specJson("{\"规格\":\"50ml\"}").number(1).amount(new BigDecimal("129.00")).build()));
        when(orderService.detailsForUser(100L)).thenReturn(vo);

        orderMvc.perform(get("/user/order/orderDetail/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.orderItems").value("敏感肌修护保湿面霜 50ml({\"规格\":\"50ml\"}) x1"))
                .andExpect(jsonPath("$.data.orderDetailList[0].productName").value("敏感肌修护保湿面霜 50ml"))
                .andExpect(jsonPath("$.data.orderDetailList[0].productId").value(1))
                .andExpect(jsonPath("$.data.orderDetailList[0].skuId").value(1001))
                .andExpect(jsonPath("$.data.orderDetailList[0].specJson").value("{\"规格\":\"50ml\"}"))
                .andExpect(jsonPath("$.data.orderDetailList[0].dishName").doesNotExist())
                .andExpect(jsonPath("$.data.orderDetailList[0].setmealId").doesNotExist());
    }
}
