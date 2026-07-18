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
    public void testParseSizeMetrics_mismatchedPartitions() throws Exception {
        String logContent = "2026-05-21 00:06:50 - check_partition_sizes.py - INFO    : "
                + "sum of sizes of ['system', 'vendor'] "
                + "is less than or equal to BOARD_SUPER_PARTITION_SIZE:\n"
                + "952123392+1068298240 == 2020421632 <= 8531214336 == 8531214336\n";

        mTestLogFile = FileUtil.createTempFile("partition_stats", ".log");
        FileUtil.writeToFile(logContent, mTestLogFile);

        SuperPartitionStats.ParsedMetrics result = mSuperPartitionStats.parseSizeMetrics(mTestLogFile);

        Assert.assertTrue(result.testMetrics.isEmpty());
        Assert.assertTrue(result.runMetrics.isEmpty());
    }
}
