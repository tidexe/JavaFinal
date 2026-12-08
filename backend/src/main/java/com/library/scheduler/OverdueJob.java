package com.library.scheduler;

import com.library.service.BorrowService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily overdue scan at 02:00 Asia/Shanghai: flips BORROWED records whose
 * due date has passed to OVERDUE and refreshes the matching fine rows.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class OverdueJob {

    private final BorrowService borrowService;

    @Scheduled(cron = "${library.overdue-cron:0 0 2 * * *}", zone = "Asia/Shanghai")
    public void scan() {
        try {
            int marked = borrowService.markOverdue();
            log.info("Overdue scan finished: {} record(s) marked OVERDUE", marked);
        } catch (Exception ex) {
            log.error("Overdue scan failed", ex);
        }
    }
}
