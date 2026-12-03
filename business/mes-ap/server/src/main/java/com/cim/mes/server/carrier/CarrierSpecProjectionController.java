package com.cim.mes.server.carrier;

import java.util.List;

import com.cim.spring.support.web.Result;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 载具规格投影查询 API——只读本库投影，不跨 AP 直调 MDS（载具管理设计 v2 §7）。
 *
 * <p>批量创建选型（state=ACTIVE）与规格投影只读页共用；需要完整建模数据
 * （规格全量字段/历史版本）时到 MDS 载具规格页查询。</p>
 */
@RestController
@RequestMapping("/api/v1/mes")
@RequiredArgsConstructor
public class CarrierSpecProjectionController {

    private final MesCarrierSpecRepository repository;

    @GetMapping("/carrier-specs")
    public Result<List<MesCarrierSpec>> specs(
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String keyword) {
        return Result.ok(repository.search(
                state == null || state.isBlank() ? null : state,
                keyword == null || keyword.isBlank() ? null : keyword));
    }
}
