package com.goatcompass.profile.application.command;

import java.time.Instant;
import java.util.List;

public final class ProfileCommands {
    private ProfileCommands() {
    }

    public record AssessSkillCommand(String skillCode, int level) {
    }

    public record MergeSkillsCommand(List<Entry> entries) {

        public record Entry(String skillCode, int level, Instant assessedAt) {
        }
    }

    public record ReplaceTargetsCommand(List<String> occupationCodes) {
    }
}
