/*
 * Copyright 2018 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.google.ar.core.examples.java.computervision;

import java.nio.ByteBuffer;

/** Detects edges from input YUV image. */
public class EdgeDetector {
  public static final byte EDGE_PIXEL_VALUE = (byte) 0xFF;
  private static final byte NON_EDGE_PIXEL_VALUE = (byte) 0x1F;
  private static final int UNSIGNED_BYTE_MASK = 0xFF;
  private static final int SOBEL_EDGE_THRESHOLD = 128 * 128;

  private byte[] inputPixels = new byte[0]; // Reuse java byte array to avoid multiple allocations.
  private byte[] outputPixels = new byte[0]; // Reuse java byte array to avoid multiple allocations.
  private int lastWidth = 0;
  private int lastHeight = 0;

  /**
   * Process a grayscale image using the Sobel edge detector.
   *
   * <p>Note: The returned {@link ByteBuffer} wraps a reusable internal byte array whose contents
   * will be overwritten on subsequent invocations of {@code detect()}. Callers must consume or copy
   * the returned buffer before invoking this method again. A writable heap buffer view is returned
   * (rather than a read-only buffer view) so {@link ByteBuffer#hasArray()} remains {@code true} for
   * callers such as {@link ComputerVisionActivity} that pass the buffer to {@code CpuImageRenderer}
   * and {@link android.opengl.GLES20#glTexImage2D}.
   *
   * @param width image width.
   * @param height image height.
   * @param stride image stride (number of bytes per row, equals to width if no row padding).
   * @param input bytes of the image, assumed single channel grayscale of size [stride * height].
   * @return bytes of the processed image, where the byte value is the strength of the edge at that
   *     pixel. Number of bytes is width * height, row padding (if any) is removed.
   */
  public synchronized ByteBuffer detect(int width, int height, int stride, ByteBuffer input) {
    if (input == null) {
      throw new IllegalArgumentException("Input buffer must not be null.");
    }
    if (width <= 0 || height <= 0 || stride < width) {
      throw new IllegalArgumentException(
          String.format(
              "Invalid image dimensions: width=%d, height=%d, stride=%d", width, height, stride));
    }
    input.position(0);
    int minInputBytes = (height - 1) * stride + width;
    if (input.remaining() < minInputBytes) {
      throw new IllegalArgumentException(
          String.format(
              "Input buffer remaining (%d) is smaller than minimum required bytes (%d).",
              input.remaining(), minInputBytes));
    }

    // Reallocate input byte array if its size is different from the required size.
    if (inputPixels.length != stride * height) {
      inputPixels = new byte[stride * height];
    }

    // Reuse output byte array to eliminate Large Object Space (LOS) GC thrashing. Reallocate when
    // dimensions change (including transposed dimensions with equal area) so the 1-pixel border
    // not written by the Sobel loop is zeroed out.
    if (outputPixels.length != width * height || lastWidth != width || lastHeight != height) {
      outputPixels = new byte[width * height];
      lastWidth = width;
      lastHeight = height;
    }

    // Copy input buffer into a java array for ease of access. This is not the most optimal
    // way to process an image, but used here for simplicity.
    // Note: On certain devices with specific resolution where the stride is not equal to the width.
    // In such situation the memory allocated for the frame may not be exact multiple of stride x
    // height hence the capacity of the ByteBuffer could be less. To handle such situations it will
    // be better to transfer the exact amount of image bytes to the destination bytes.
    input.get(inputPixels, 0, Math.min(input.remaining(), inputPixels.length));

    // Detect edges.
    for (int j = 1; j < height - 1; j++) {
      for (int i = 1; i < width - 1; i++) {
        // Offset of the pixel at [i, j] of the input image.
        int offset = (j * stride) + i;

        // Neighbour pixels around the pixel at [i, j].
        int a00 = inputPixels[offset - stride - 1] & UNSIGNED_BYTE_MASK;
        int a01 = inputPixels[offset - stride] & UNSIGNED_BYTE_MASK;
        int a02 = inputPixels[offset - stride + 1] & UNSIGNED_BYTE_MASK;
        int a10 = inputPixels[offset - 1] & UNSIGNED_BYTE_MASK;
        int a12 = inputPixels[offset + 1] & UNSIGNED_BYTE_MASK;
        int a20 = inputPixels[offset + stride - 1] & UNSIGNED_BYTE_MASK;
        int a21 = inputPixels[offset + stride] & UNSIGNED_BYTE_MASK;
        int a22 = inputPixels[offset + stride + 1] & UNSIGNED_BYTE_MASK;

        // Sobel X filter:
        //   -1, 0, 1,
        //   -2, 0, 2,
        //   -1, 0, 1
        int xSum = -a00 - (2 * a10) - a20 + a02 + (2 * a12) + a22;

        // Sobel Y filter:
        //    1, 2, 1,
        //    0, 0, 0,
        //   -1, -2, -1
        int ySum = a00 + (2 * a01) + a02 - a20 - (2 * a21) - a22;

        if ((xSum * xSum) + (ySum * ySum) > SOBEL_EDGE_THRESHOLD) {
          outputPixels[(j * width) + i] = EDGE_PIXEL_VALUE;
        } else {
          outputPixels[(j * width) + i] = NON_EDGE_PIXEL_VALUE;
        }
      }
    }

    return ByteBuffer.wrap(outputPixels);
  }
}
