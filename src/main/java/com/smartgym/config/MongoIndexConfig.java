package com.smartgym.config;

import com.mongodb.DuplicateKeyException;
import com.smartgym.model.Attendance;
import com.smartgym.model.Member;
import com.smartgym.model.Membership;
import com.smartgym.model.Payment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

@Component
public class MongoIndexConfig {
    private static final Logger log = LoggerFactory.getLogger(MongoIndexConfig.class);
    private final MongoTemplate mongo;

    public MongoIndexConfig(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ensureIndexes() {
        ensure(Member.class, new Index().on("phone", Sort.Direction.ASC));
        ensure(Member.class, new Index().on("deleted", Sort.Direction.ASC).on("active", Sort.Direction.ASC));
        ensure(Membership.class, new Index().on("memberId", Sort.Direction.ASC).on("status", Sort.Direction.ASC));
        ensure(Membership.class, new Index().on("expiryDate", Sort.Direction.ASC));
        ensure(Attendance.class, new Index().on("memberId", Sort.Direction.ASC).on("date", Sort.Direction.ASC));
        ensure(Payment.class, new Index().on("memberId", Sort.Direction.ASC).on("createdDate", Sort.Direction.DESC));

        try {
            mongo.indexOps(Payment.class).ensureIndex(
                    new Index().on("receiptNo", Sort.Direction.ASC).sparse().unique());
        } catch (DuplicateKeyException e) {
            log.warn("Payment receiptNo unique index not created because existing duplicate/non-compatible values were found");
        } catch (Exception e) {
            log.warn("Unable to ensure Payment receiptNo unique index: {}", e.getMessage());
        }
    }

    private void ensure(Class<?> type, Index index) {
        try {
            mongo.indexOps(type).ensureIndex(index);
        } catch (Exception e) {
            log.warn("Unable to ensure MongoDB index for {}: {}", type.getSimpleName(), e.getMessage());
        }
    }
}
