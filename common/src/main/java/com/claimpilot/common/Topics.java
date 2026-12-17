package com.claimpilot.common;

/** Constants usable in annotations; they must match Step#cmdTopic / Step#evtTopic. */
public final class Topics {
    private Topics() {}
    public static final String PREFIX = "claimpilot.";

    public static final String CMD_INTAKE = "claimpilot.cmd.intake";
    public static final String CMD_COVERAGE = "claimpilot.cmd.coverage";
    public static final String CMD_FRAUD = "claimpilot.cmd.fraud";
    public static final String CMD_VALUATION = "claimpilot.cmd.valuation";
    public static final String CMD_DECISION = "claimpilot.cmd.decision";

    public static final String EVT_INTAKE = "claimpilot.evt.intake";
    public static final String EVT_COVERAGE = "claimpilot.evt.coverage";
    public static final String EVT_FRAUD = "claimpilot.evt.fraud";
    public static final String EVT_VALUATION = "claimpilot.evt.valuation";
    public static final String EVT_DECISION = "claimpilot.evt.decision";
}
