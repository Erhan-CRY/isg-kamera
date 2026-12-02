package com.mekotek.goz;

/** Plain data objects used by the UI, database and export layers. */
public final class Models {
    public static final String TYPE_MACHINE = "machine";
    public static final String TYPE_PART = "part";
    public static final String TYPE_UNKNOWN = "unknown";

    private Models() { }

    public static class Machine {
        public long id;
        public String name = "";
        public String code = "";
        public String location = "";
        public String description = "";
        public String notes = "";
        public String coverPath;
        public long createdAt;
        public long updatedAt;
        public int partCount;
        public int sampleCount;
    }

    public static class Part {
        public long id;
        public long machineId;
        public String name = "";
        public String code = "";
        public String description = "";
        public String usageInfo = "";
        public String maintenanceInfo = "";
        public String criticality = "Normal";
        public String coverPath;
        public long createdAt;
        public long updatedAt;
        public int sampleCount;
        public String machineName = "";
        public String machineCode = "";
        public String machineLocation = "";
    }

    public static class Sample {
        public long id;
        public String entityType;
        public long entityId;
        public String imagePath;
        public byte[] features;
        public long createdAt;
    }

    public static class Recognition {
        public long id;
        public String entityType;
        public long entityId;
        public String title = "";
        public String subtitle = "";
        public String details = "";
        public String imagePath;
        public float confidence;
        public long createdAt;
    }

    public static class ProductionCheck {
        public long id;
        public String entityType = TYPE_UNKNOWN;
        public long entityId;
        public String title = "";
        public String machineInfo = "";
        public String productCode = "";
        public String status = "Uygun";
        public String note = "";
        public String imagePath;
        public float confidence;
        public long createdAt;
    }

    public static class Match {
        public String entityType;
        public long entityId;
        public long sampleId;
        public String imagePath;
        public float score;
        public float secondScore;
        public int supportingSamples;
    }

    public static class Stats {
        public int machines;
        public int parts;
        public int samples;
        public int recognitions;
        public int checks;
    }
}