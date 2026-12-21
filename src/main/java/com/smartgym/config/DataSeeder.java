package com.smartgym.config;

import com.smartgym.model.MembershipPlan;
import com.smartgym.model.NotificationSettings;
import com.smartgym.repository.MembershipPlanRepository;
import com.smartgym.repository.NotificationSettingsRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** On first start, creates the three default plans and the notification settings document. */
@Component
public class DataSeeder implements CommandLineRunner {
    private final MembershipPlanRepository plans;
    private final NotificationSettingsRepository settings;

    public DataSeeder(MembershipPlanRepository plans, NotificationSettingsRepository settings) {
        this.plans = plans;
        this.settings = settings;
    }

    @Override
    public void run(String... args) {
        if (plans.count() == 0) {
            plans.save(plan("Monthly", 1, 1000, "Pay month by month"));
            plans.save(plan("Quarterly", 3, 2700, "3 months, save 10%"));
            plans.save(plan("Yearly", 12, 9600, "12 months, best value"));
        }
        if (!settings.existsById(NotificationSettings.SINGLETON_ID)) {
            settings.save(new NotificationSettings());
        }
    }

    private MembershipPlan plan(String name, int months, double price, String description) {
        MembershipPlan p = new MembershipPlan();
        p.name = name;
        p.durationMonths = months;
        p.price = BigDecimal.valueOf(price);
        p.description = description;
        return p;
    }
}
