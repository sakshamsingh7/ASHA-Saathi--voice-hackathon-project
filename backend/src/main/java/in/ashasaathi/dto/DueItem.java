package in.ashasaathi.dto;

import java.time.LocalDate;

/** One line on the "kiske ghar jaana hai" list. */
public class DueItem {
    public Long beneficiaryId;
    public String name;
    public String village;
    public String type;
    public String task;
    public LocalDate dueDate;
    public long daysLate;
    /** OVERDUE | TODAY | UPCOMING */
    public String status;
    public boolean highRisk;
    public int priority;

    public DueItem(Long id, String name, String village, String type, String task, LocalDate due) {
        this.beneficiaryId = id;
        this.name = name;
        this.village = village;
        this.type = type;
        this.task = task;
        this.dueDate = due;
    }
}
