package com.claimpilot.common;

/** The pipeline every claim travels through, in order. */
public enum Step {
    INTAKE, COVERAGE, FRAUD, VALUATION, DECISION;

    public String cmdTopic() { return Topics.PREFIX + "cmd." + name().toLowerCase(); }
    public String evtTopic() { return Topics.PREFIX + "evt." + name().toLowerCase(); }

    public Step next() { return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null; }
}
