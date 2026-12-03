package com.cim.mes.server.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotClass;
import com.cim.mes.server.order.domain.LotEventRepository;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.LotStatus;
import com.cim.mes.server.order.domain.LotType;
import com.cim.mes.server.order.domain.NpwLotCommand;
import com.cim.mes.server.order.domain.NpwLotService;
import com.cim.mes.server.order.domain.NpwSourceBank;
import com.cim.mes.server.order.domain.NpwSourceLot;
import com.cim.mes.server.order.domain.NpwSourceLotRepository;
import com.cim.mes.server.order.domain.NpwSourceStatus;
import com.cim.mes.server.order.domain.NpwTriggerType;
import com.cim.mes.server.order.domain.NpwType;
import com.cim.spring.support.web.BizException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/** NPW 批次三条硬规则验收：片源数量守恒、作废回退留痕、已发放不可取消。 */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:mes-npw-test;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "cim.auth.enabled=false",
        "cim.mq.enabled=false"
})
class NpwLotServiceTest {

    @Autowired private NpwLotService service;
    @Autowired private LotRepository lotRepository;
    @Autowired private LotEventRepository eventRepository;
    @Autowired private NpwSourceLotRepository sourceRepository;
    @Autowired private IdGenerator idGenerator;

    @BeforeEach
    void clean() {
        eventRepository.deleteAll();
        lotRepository.deleteAll();
        sourceRepository.deleteAll();
    }

    @Test
    void npwQuantityNeverExceedsSourceAvailability() {
        source("NPW-SRC-QTY", "10");

        assertKey(() -> service.create(cmd("NPW-SRC-QTY", "11")), "mes.biz.npw.qtyExceeded");
        Lot lot = service.create(cmd("NPW-SRC-QTY", "6"));
        assertThat(lot.getLotNo()).startsWith("NPL-");
        assertThat(lot.getLotClass()).isEqualTo(LotClass.NPW);
        assertThat(lot.getWorkOrderNo()).isNull();
        assertThat(lot.getProductOrderNo()).isNull();
        assertThat(lot.getNpwStage().name()).isEqualTo("WAIT_INUSE");
        assertAvailability("NPW-SRC-QTY", "4");

        assertKey(() -> service.create(cmd("NPW-SRC-QTY", "5")), "mes.biz.npw.qtyExceeded");
        service.create(cmd("NPW-SRC-QTY", "4"));
        assertAvailability("NPW-SRC-QTY", "0");
        assertThat(sourceRepository.findBySourceLotNoAndDeletedFalse("NPW-SRC-QTY").orElseThrow()
                .getStatus()).isEqualTo(NpwSourceStatus.EXHAUSTED);
    }

    @Test
    void cancelReturnsQuantityAndLeavesTrace() {
        source("NPW-SRC-CANCEL", "10");
        Lot lot = service.create(cmd("NPW-SRC-CANCEL", "4"));

        Lot cancelled = service.cancel(lot.getLotNo(), "QUALITY_HOLD");
        assertThat(cancelled.getStatus()).isEqualTo(LotStatus.CANCELLED);
        assertThat(cancelled.getCancelledAt()).isNotNull();
        assertThat(cancelled.getQtyAvailable()).isEqualByComparingTo("0");
        assertAvailability("NPW-SRC-CANCEL", "10");
        assertThat(eventRepository.findByLotNoAndDeletedFalseOrderByOccurredAtAsc(lot.getLotNo()))
                .extracting(e -> e.getEventType())
                .containsExactly("CREATE", "CANCEL");

        assertKey(() -> service.cancel(lot.getLotNo(), "TEST"), "mes.biz.npw.cancelInvalid");
        assertThat(service.create(cmd("NPW-SRC-CANCEL", "10")).getQty()).isEqualByComparingTo("10");
    }

    @Test
    void releasedNpwLotCannotBeCancelled() {
        source("NPW-SRC-RELEASE", "10");
        Lot lot = service.create(cmd("NPW-SRC-RELEASE", "3"));
        assertThat(service.release(lot.getLotNo()).getStatus()).isEqualTo(LotStatus.RELEASED);
        assertThat(lotRepository.findByLotNoAndDeletedFalse(lot.getLotNo()).orElseThrow()
                .getNpwStage().name()).isEqualTo("IN_USE");

        assertKey(() -> service.cancel(lot.getLotNo(), "TEST"), "mes.biz.npw.cancelInvalid");
        assertAvailability("NPW-SRC-RELEASE", "7");
    }

    @Test
    void completedNpwLotCannotBeCancelled() {
        source("NPW-SRC-DONE", "10");
        Lot lot = service.create(cmd("NPW-SRC-DONE", "4"));
        lot.setQtyCompleted(new BigDecimal("2"));
        lotRepository.save(lot);
        assertKey(() -> service.cancel(lot.getLotNo(), "TEST"), "mes.biz.npw.cancelInvalid");
    }

    @Test
    void productLotCannotBeReadThroughNpwService() {
        source("NPW-SRC-OTHER", "10");
        Lot productLot = new Lot();
        productLot.setId(idGenerator.nextId());
        productLot.setLotNo("LOT-NPW-TEST");
        productLot.setLotClass(LotClass.PRODUCT);
        productLot.setLotType(LotType.PRODUCTION);
        productLot.setQty(BigDecimal.ONE);
        productLot.setUom("EA");
        productLot.setStatus(LotStatus.CREATED);
        lotRepository.save(productLot);

        assertKey(() -> service.release(productLot.getLotNo()), "mes.biz.npw.notFound");
    }

    private NpwSourceLot source(String no, String qty) {
        NpwSourceLot s = new NpwSourceLot();
        s.setId(idGenerator.nextId());
        s.setSourceLotNo(no);
        s.setNpwType(NpwType.MONITOR);
        s.setWaferGrade("NEW1");
        s.setQtyTotal(new BigDecimal(qty));
        s.setQtyAvailable(new BigDecimal(qty));
        s.setUom("EA");
        s.setBank(NpwSourceBank.WAIT_INUSE);
        s.setCarrierId("FOUP-" + no);
        s.setSlotCount(25);
        s.setStatus(NpwSourceStatus.AVAILABLE);
        return sourceRepository.save(s);
    }

    private NpwLotCommand cmd(String sourceLotNo, String qty) {
        return new NpwLotCommand(sourceLotNo, new BigDecimal(qty), NpwType.MONITOR,
                NpwTriggerType.MANUAL, "PIE-TEST", "监控", "ETCH-01", null,
                "MON-TEST", "V1", null, 25, null, null);
    }

    private void assertAvailability(String sourceLotNo, String expected) {
        assertThat(sourceRepository.findBySourceLotNoAndDeletedFalse(sourceLotNo).orElseThrow()
                .getQtyAvailable()).isEqualByComparingTo(expected);
    }

    private static void assertKey(Runnable action, String expectedKey) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).getI18nKey()).isEqualTo(expectedKey));
    }
}
