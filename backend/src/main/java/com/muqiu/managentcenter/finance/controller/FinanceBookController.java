package com.muqiu.managentcenter.finance.controller;

import com.muqiu.managentcenter.common.ApiResponse;
import com.muqiu.managentcenter.finance.service.FinanceBookService;
import com.muqiu.managentcenter.finance.vo.BookView;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 账本入口，账本由登录身份推导。 */
@RestController
@RequestMapping("/api/finance")
public class FinanceBookController {
    /** 入口日志。 */ private static final Logger log = LoggerFactory.getLogger(FinanceBookController.class);
    /** 账本业务。 */ private final FinanceBookService service;
    /** 注入账本业务。 */ public FinanceBookController(FinanceBookService service) { this.service = service; }

    /** 获取当前账本，首次访问自动初始化。 */
    @GetMapping("/book")
    public ApiResponse<BookView> current() {
        log.info("[记账] 获取账本");
        return ApiResponse.success(service.currentBookView());
    }
}
