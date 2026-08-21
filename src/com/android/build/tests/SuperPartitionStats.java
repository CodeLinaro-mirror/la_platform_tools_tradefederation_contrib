/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.build.tests;

import com.android.ddmlib.Log;
import com.android.tradefed.build.IBuildInfo;
import com.android.tradefed.config.Option;
import com.android.tradefed.config.OptionClass;
import com.android.tradefed.device.DeviceNotAvailableException;
import com.android.tradefed.log.LogUtil.CLog;
import com.android.tradefed.metrics.proto.MetricMeasurement.Metric;
import com.android.tradefed.result.ITestInvocationListener;
import com.android.tradefed.result.TestDescription;
import com.android.tradefed.testtype.IBuildReceiver;
import com.android.tradefed.testtype.IRemoteTest;
import com.android.tradefed.util.FileUtil;
import com.android.tradefed.util.proto.TfMetricProtoUtil;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A device-less test that parses standard Android build partition stats log and performs reporting.
 */
@OptionClass(alias = "super-partition-stats")
public class SuperPartitionStats implements IRemoteTest, IBuildReceiver {

    private static final String PARTITION_SIZES = "partitionSizes";
    private static final Set<String> TARGET_PARTITIONS = new HashSet<>(Arrays.asList(
            "product", "system", "system_dlkm", "system_ext", "vendor", "vendor_dlkm",
            "system_other"));
    private static final Set<String> REQUIRED_PARTITIONS = new HashSet<>(Arrays.asList(
            "product", "system", "system_ext", "vendor", "vendor_dlkm", "system_other"));

    @Option(
            name = "size-log-file",
            description = "Specify the name of the log file containing partition sizes.")
    private String mSizeLogFileName = "check_all_partition_sizes.log";

    @Option(
            name = "file-from-build-info",
            description = "If the size-log-file references a file from build info, or local.")
    private boolean mFileFromBuildInfo = true;

    private IBuildInfo mBuildInfo;

    @Override
    public void setBuild(IBuildInfo buildInfo) {
        mBuildInfo = buildInfo;
    }

    /** Container for separating test-level and run-level metrics. */
    protected static class ParsedMetrics {
        Map<String, String> testMetrics = new HashMap<>();
        Map<String, String> runMetrics = new HashMap<>();
    }

    @Override
    public void run(ITestInvocationListener listener) throws DeviceNotAvailableException {
        long start = System.currentTimeMillis();
        listener.testRunStarted("super-partition-stats-run", 1);

        File sizeLogFile;
        if (mFileFromBuildInfo) {
            sizeLogFile = mBuildInfo.getFile(mSizeLogFileName);
        } else {
            sizeLogFile = new File(mSizeLogFileName);
        }

        if (sizeLogFile == null || !sizeLogFile.exists()) {
            throw new RuntimeException(
                    "Invalid log file (" + mSizeLogFileName + ") specified or it does not exist.");
        }

        TestDescription td = new TestDescription("super_partition_sizes", PARTITION_SIZES);
        listener.testStarted(td);

        ParsedMetrics parsedMetrics = new ParsedMetrics();
        try {
            ParsedMetrics sizeMetrics = parseSizeMetrics(sizeLogFile);
            parsedMetrics.testMetrics.putAll(sizeMetrics.testMetrics);
            parsedMetrics.runMetrics.putAll(sizeMetrics.runMetrics);
        } catch (IOException ioe) {
            String message = String.format(
                    "Failed to parse partition stats file: %s",
                    sizeLogFile.getAbsolutePath());
            CLog.e(message);
            CLog.e(ioe);
            listener.testFailed(td, ioe.toString());
            listener.testEnded(td, new HashMap<String, Metric>());
            listener.testRunFailed(message);
            listener.testRunEnded(
                    System.currentTimeMillis() - start, new HashMap<String, Metric>());
            throw new RuntimeException(message, ioe);
        }

        String logOutput = String.format(
                "Partition sizes: %s, Run metrics: %s",
                parsedMetrics.testMetrics.toString(),
                parsedMetrics.runMetrics.toString());
        if (mFileFromBuildInfo) {
            CLog.v(logOutput);
        } else {
            CLog.logAndDisplay(Log.LogLevel.VERBOSE, logOutput);
        }
        listener.testEnded(td, TfMetricProtoUtil.upgradeConvert(parsedMetrics.testMetrics));

        listener.testRunEnded(
                System.currentTimeMillis() - start,
                TfMetricProtoUtil.upgradeConvert(parsedMetrics.runMetrics));
    }

    /**
     * Parse the log file to extract partition sizes and their sums.
     */
    protected ParsedMetrics parseSizeMetrics(File logFile) throws IOException {
        ParsedMetrics result = new ParsedMetrics();
        String content = FileUtil.readStringFromFile(logFile);
        String[] lines = content.split("\n");

        // Example of the target log lines being matched:
        // 2026-05-21 00:06:50 - check_partition_sizes.py - INFO    : sum of sizes of ['product',
        // 'system', 'system_dlkm', 'system_ext', 'vendor', 'vendor_dlkm', 'system_other'] is less
        // than or equal to BOARD_SUPER_PARTITION_SIZE:
        // 4702998528+952123392+13524992+534695936+1068298240+27648000+187813888 == 7487102976 <=
        // 8531214336 == 8531214336

        // Matcher for the log array lines and the specific board target
        Pattern namePattern = Pattern.compile(
                "sum of sizes of \\[(.*?)\\].*?BOARD_SUPER_PARTITION_SIZE:");
        // Matcher for the mathematical expression line
        // Captures: 1=sizes expression, 2=evaluated sum, 3=limit expression, 4=evaluated limit value
        // All groups are mandatory to ensure we parse both sum and limit together.
        Pattern valuePattern = Pattern.compile(
                "([0-9\\+]+)\\s*==\\s*(\\d+)\\s*[<>=!]+\\s*(.*?)\\s*==\\s*(\\d+)");

        for (int i = 0; i < lines.length - 1; i++) {
            Matcher nameMatcher = namePattern.matcher(lines[i]);
            if (nameMatcher.find()) {
                // e.g. Extract "'product', 'system', 'system_dlkm'..." ->
                // "product,system,system_dlkm..."
                String partitionsStr = nameMatcher.group(1).replace("'", "").replace(" ", "");
                String[] partitions = partitionsStr.split(",");

                // We only care about lines listing individual partitions rather than aggregate entries
                Set<String> parsedPartitions = new HashSet<>(Arrays.asList(partitions));
                if (TARGET_PARTITIONS.containsAll(parsedPartitions)
                        && parsedPartitions.containsAll(REQUIRED_PARTITIONS)) {
                    Matcher valueMatcher = valuePattern.matcher(lines[i+1]);
                    if (valueMatcher.find()) {
                        // Split the sizes by "+"
                        String[] sizes = valueMatcher.group(1).split("\\+");
                        // The sum total after "=="
                        String sum = valueMatcher.group(2);
                        // The evaluated limit value at the end of the line (group 4)
                        String limit = valueMatcher.group(4);

                        // Use <= instead of == for defensive programming. The build system might
                        // append extra values (e.g., + 1048576 for metadata) to the sizes array.
                        //
                        // Example log with metadata:
                        // 2026-05-21 00:06:50 - check_partition_sizes.py - INFO    : sum of
                        // sizes of ['google_dynamic_partitions'] plus 1M metadata is less
                        // than or equal to BOARD_SUPER_PARTITION_SIZE:
                        // 8527020032+1048576 == 8528068608 <= 8531214336 == 8531214336
                        //
                        // This ensures we don't hit an IndexOutOfBoundsException in the loop below.
                        if (partitions.length <= sizes.length) {
                            for (int j = 0; j < partitions.length; j++) {
                                result.testMetrics.put(partitions[j], sizes[j]);
                            }

                            result.runMetrics.put("used_super_partition_size", sum);
                            result.runMetrics.put("super_partition_size_error_limit", limit);

                            // We found what we need, stop parsing the rest of the file
                            break;
                        }
                    }
                }
            }
        }
        return result;
    }
}
