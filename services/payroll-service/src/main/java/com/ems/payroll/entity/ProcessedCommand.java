package com.ems.payroll.entity;

import com.ems.payroll.event.OnboardingReplyType;
import jakarta.persistence.*;
import java.time.Instant;

// Remembers the answer to each command. A repeated command gets the same
// answer again, but is not carried out twice.
@Entity
@Table(name = "processed_commands")
public class ProcessedCommand {

    // Onboarding ID and command type
    @Id
    private String commandId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OnboardingReplyType replyType;

    private String reason;

    @Column(nullable = false)
    private Instant processedAt;

    public ProcessedCommand() {
    }

    public ProcessedCommand(String commandId, OnboardingReplyType replyType,
                            String reason, Instant processedAt) {
        this.commandId = commandId;
        this.replyType = replyType;
        this.reason = reason;
        this.processedAt = processedAt;
    }

    public String getCommandId() {
        return commandId;
    }

    public OnboardingReplyType getReplyType() {
        return replyType;
    }

    public String getReason() {
        return reason;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
