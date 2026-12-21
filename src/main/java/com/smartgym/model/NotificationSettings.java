package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/** Collection: notification_settings. A single document for the (single) gym. */
@Document(collection = "notification_settings")
public class NotificationSettings {
    public static final String SINGLETON_ID = "gym-settings";

    @Id
    public String id = SINGLETON_ID;
    public String gymName = "My Gym";
    /** WhatsApp number of the gym manager who also receives every alert. */
    public String managerPhone;
    public boolean whatsappEnabled = false;
    /** Reminder goes out this many days before expiry (default 2). */
    public int reminderDaysBefore = 2;
    /** Follow-up goes out this many days after expiry (default 4, so 22 Dec -> 26 Dec). */
    public int followUpDaysAfter = 4;
    public String notificationTime = "09:00";
    public String gymAddress;
    public String gymPhone;
    public String logoUrl;
}
