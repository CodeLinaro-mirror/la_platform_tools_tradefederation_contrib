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

import com.android.tradefed.util.FileUtil;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

import java.io.File;

/** Unit tests for {@link SuperPartitionStats} */
@RunWith(JUnit4.class)
public class SuperPartitionStatsTest {

    private SuperPartitionStats mSuperPartitionStats;
    private File mTestLogFile;

    @Before
    public void setup() throws Exception {
        mSuperPartitionStats = new SuperPartitionStats();
    }

    @After
    public void tearDown() throws Exception {
        FileUtil.deleteFile(mTestLogFile);
    }

    @Test
    public void testParseSizeMetrics_validLog() throws Exception {
        String logContent = "2026-05-21 00:06:50 - check_partition_sizes.py - INFO    : "
                + "sum of sizes of ['product', 'system', 'system_dlkm', 'system_ext', 'vendor', 'vendor_dlkm', 'system_other'] "
                + "is less than or equal to BOARD_SUPER_PARTITION_SIZE:\n"
                + "4702998528+952123392+13524992+534695936+1068298240+27648000+187813888 == 7487102976 <= 8531214336 == 8531214336\n";

        mTestLogFile = FileUtil.createTempFile("partition_stats", ".log");
        FileUtil.writeToFile(logContent, mTestLogFile);

        SuperPartitionStats.ParsedMetrics result = mSuperPartitionStats.parseSizeMetrics(mTestLogFile);

        // Verify test metrics
        Assert.assertEquals("4702998528", result.testMetrics.get("product"));
        Assert.assertEquals("952123392", result.testMetrics.get("system"));
        Assert.assertEquals("13524992", result.testMetrics.get("system_dlkm"));
        Assert.assertEquals("534695936", result.testMetrics.get("system_ext"));
        Assert.assertEquals("1068298240", result.testMetrics.get("vendor"));
        Assert.assertEquals("27648000", result.testMetrics.get("vendor_dlkm"));
        Assert.assertEquals("187813888", result.testMetrics.get("system_other"));
        Assert.assertEquals(7, result.testMetrics.size());

        // Verify run metrics
        Assert.assertEquals("7487102976", result.runMetrics.get("used_super_partition_size"));
        Assert.assertEquals("8531214336", result.runMetrics.get("super_partition_size_error_limit"));
        Assert.assertEquals(2, result.runMetrics.size());
    }

    @Test
    public void testParseSizeMetrics_withMetadata() throws Exception {
        String logContent = "2026-05-21 00:06:50 - check_partition_sizes.py - INFO    : "
                + "sum of sizes of ['product', 'system', 'system_dlkm', 'system_ext', 'vendor', 'vendor_dlkm', 'system_other'] "
                + "is less than or equal to BOARD_SUPER_PARTITION_SIZE:\n"
                + "4702998528+952123392+13524992+534695936+1068298240+27648000+187813888+1048576 == 7488151552 <= 8531214336 == 8531214336\n";

        mTestLogFile = FileUtil.createTempFile("partition_stats", ".log");
        FileUtil.writeToFile(logContent, mTestLogFile);

        SuperPartitionStats.ParsedMetrics result = mSuperPartitionStats.parseSizeMetrics(mTestLogFile);

        // Verify test metrics (ignoring the last extra metadata value in sizes array, matching partitions length)
        Assert.assertEquals("4702998528", result.testMetrics.get("product"));
        Assert.assertEquals("952123392", result.testMetrics.get("system"));
        Assert.assertEquals("13524992", result.testMetrics.get("system_dlkm"));
        Assert.assertEquals("534695936", result.testMetrics.get("system_ext"));
        Assert.assertEquals("1068298240", result.testMetrics.get("vendor"));
        Assert.assertEquals("27648000", result.testMetrics.get("vendor_dlkm"));
        Assert.assertEquals("187813888", result.testMetrics.get("system_other"));
        Assert.assertEquals(7, result.testMetrics.size());

        // Verify run metrics
        Assert.assertEquals("7488151552", result.runMetrics.get("used_super_partition_size"));
        Assert.assertEquals("8531214336", result.runMetrics.get("super_partition_size_error_limit"));
        Assert.assertEquals(2, result.runMetrics.size());
    }

    @Test
    public void testParseSizeMetrics_withoutSystemDlkm() throws Exception {
        String logContent = "2026-08-21 01:19:29 - check_partition_sizes.py - INFO    : "
                + "sum of sizes of ['product', 'system', 'system_ext', 'vendor', 'vendor_dlkm', 'system_other'] "
                + "is less than or equal to BOARD_SUPER_PARTITION_SIZE:\n"
                + "4327419904+1149345792+503234560+765407232+53788672+190951424 == 6990147584 <= 8531214336 == 8531214336\n";

        mTestLogFile = FileUtil.createTempFile("partition_stats", ".log");
        FileUtil.writeToFile(logContent, mTestLogFile);

        SuperPartitionStats.ParsedMetrics result = mSuperPartitionStats.parseSizeMetrics(mTestLogFile);

        // Verify test metrics
        Assert.assertEquals("4327419904", result.testMetrics.get("product"));
        Assert.assertEquals("1149345792", result.testMetrics.get("system"));
        Assert.assertEquals("503234560", result.testMetrics.get("system_ext"));
        Assert.assertEquals("765407232", result.testMetrics.get("vendor"));
        Assert.assertEquals("53788672", result.testMetrics.get("vendor_dlkm"));
        Assert.assertEquals("190951424", result.testMetrics.get("system_other"));
        Assert.assertNull(result.testMetrics.get("system_dlkm"));
        Assert.assertEquals(6, result.testMetrics.size());

        // Verify run metrics
        Assert.assertEquals("6990147584", result.runMetrics.get("used_super_partition_size"));
        Assert.assertEquals("8531214336", result.runMetrics.get("super_partition_size_error_limit"));
        Assert.assertEquals(2, result.runMetrics.size());
    }

    @Test
    public void testParseSizeMetrics_aggregateDynamicPartitionsIgnored() throws Exception {
        String logContent = "2026-05-21 00:06:50 - check_partition_sizes.py - INFO    : "
                + "sum of sizes of ['google_dynamic_partitions'] "
                + "is less than BOARD_SUPER_PARTITION_SIZE:\n"
                + "8527020032 == 8527020032 < 8531214336 == 8531214336\n";

        mTestLogFile = FileUtil.createTempFile("partition_stats", ".log");
        FileUtil.writeToFile(logContent, mTestLogFile);

        SuperPartitionStats.ParsedMetrics result = mSuperPartitionStats.parseSizeMetrics(mTestLogFile);

        Assert.assertTrue(result.testMetrics.isEmpty());
        Assert.assertTrue(result.runMetrics.isEmpty());
    }

    @Test
    public void testParseSizeMetrics_unknownPartitions() throws Exception {
        String logContent = "2026-05-21 00:06:50 - check_partition_sizes.py - INFO    : "
                + "sum of sizes of ['unknown_partition', 'system', 'vendor'] "
                + "is less than or equal to BOARD_SUPER_PARTITION_SIZE:\n"
                + "100+200+300 == 600 <= 8531214336 == 8531214336\n";

        mTestLogFile = FileUtil.createTempFile("partition_stats", ".log");
        FileUtil.writeToFile(logContent, mTestLogFile);

        SuperPartitionStats.ParsedMetrics result = mSuperPartitionStats.parseSizeMetrics(mTestLogFile);

        Assert.assertTrue(result.testMetrics.isEmpty());
        Assert.assertTrue(result.runMetrics.isEmpty());
    }

    @Test
    public void testParseSizeMetrics_missingRequiredPartitions() throws Exception {
        String logContent = "2026-05-21 00:06:50 - check_partition_sizes.py - INFO    : "
                + "sum of sizes of ['system_other'] "
                + "is less than or equal to BOARD_SUPER_PARTITION_SIZE:\n"
                + "187813888 == 187813888 <= 8531214336 == 8531214336\n";

        mTestLogFile = FileUtil.createTempFile("partition_stats", ".log");
        FileUtil.writeToFile(logContent, mTestLogFile);

        SuperPartitionStats.ParsedMetrics result = mSuperPartitionStats.parseSizeMetrics(mTestLogFile);

        Assert.assertTrue(result.testMetrics.isEmpty());
        Assert.assertTrue(result.runMetrics.isEmpty());
    }
}
