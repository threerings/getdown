//
// Getdown - application installer, patcher and launcher
// Copyright (C) 2004-2018 Getdown authors
// https://github.com/threerings/getdown/blob/master/LICENSE

package com.threerings.getdown.tools;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.junit.*;
import org.junit.rules.TemporaryFolder;

import com.threerings.getdown.data.Digest;
import com.threerings.getdown.data.Resource;

import static org.junit.Assert.*;

/**
 * Tests that patching an old jar gives us the new one.
 */
public class JarDiffPatcherTest
{
    @Test public void testPatch () throws IOException
    {
        Map<String, byte[]> contents = new TreeMap<>();
        for (int ii = 0; ii < 20; ii++) {
            contents.put("text" + ii, text(ii * 1000));
            contents.put("noise" + ii, noise(ii * 1000));
        }
        File oldJar = createJar("old.jar", contents);

        contents.remove("text3");
        contents.remove("noise3");
        contents.put("text4", text(5000)); // changed
        contents.put("noise4", noise(5000));
        contents.put("text5", contents.put("noise5", contents.get("text5"))); // swapped
        contents.put("moved/text6", contents.remove("text6")); // moved
        contents.put("moved/noise6", contents.remove("noise6"));
        contents.put("text20", text(5000)); // added
        contents.put("noise20", noise(5000));
        File newJar = createJar("new.jar", contents);

        File patch = _folder.newFile("jar.patch");
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(patch))) {
            JarDiff.createPatch(oldJar.getPath(), newJar.getPath(), out, false);
        }
        File patched = new File(_folder.getRoot(), "patched.jar");
        new JarDiffPatcher().patchJar(oldJar.getPath(), patch.getPath(), patched, null);

        for (int version = 1; version <= Digest.VERSION; version++) {
            assertEquals(digest(version, newJar), digest(version, patched));
        }

        // what compresses is still compressed, and the rest hardly grows
        try (ZipFile zip = new ZipFile(patched)) {
            assertEquals(contents.size(), zip.size());
            for (Map.Entry<String, byte[]> entry : contents.entrySet()) {
                long size = entry.getValue().length;
                long compressed = zip.getEntry(entry.getKey()).getCompressedSize();
                boolean isText = size > 0 && entry.getValue()[0] == 'a';
                assertTrue(entry.getKey(), compressed <= (isText ? size / 2 : size + 10));
            }
        }
    }

    protected File createJar (String name, Map<String, byte[]> contents) throws IOException
    {
        File file = _folder.newFile(name);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            for (Map.Entry<String, byte[]> entry : contents.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
            }
        }
        return file;
    }

    protected String digest (int version, File file) throws IOException
    {
        return Resource.computeDigest(version, file, Digest.getMessageDigest(version), null);
    }

    /** Creates contents that compress well. */
    protected byte[] text (int length)
    {
        byte[] data = new byte[length];
        for (int ii = 0; ii < length; ii++) {
            data[ii] = (byte)(ii % 100 == 0 ? 'a' : 'a' + _random.nextInt(3));
        }
        return data;
    }

    /** Creates contents that don't compress at all. */
    protected byte[] noise (int length)
    {
        byte[] data = new byte[length];
        _random.nextBytes(data);
        if (length > 0) data[0] = 0;
        return data;
    }

    /** Seeded, so that failures repeat. */
    protected final Random _random = new Random(1);

    @Rule public final TemporaryFolder _folder = new TemporaryFolder();
}
