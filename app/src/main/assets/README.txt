Optional carb detector model
============================

Drop a trained TensorFlow Lite model here named:

    carb_detector.tflite

Contract used by TfliteCarbDetector:

- Input tensor:  1 x 320 x 320 x 3 float32, RGB, values scaled to 0..1
- Output tensor: 1 x 3 x 3 float32
    row 0 = idle speed screw   [x, y, confidence]
    row 1 = idle mixture screw [x, y, confidence]
    row 2 = float bowl bolt    [x, y, confidence]
    x and y are normalized 0..1 in the upright camera frame

If this file is missing, or the tensors do not match, the app stays in
assisted mode: the user taps each screw or aligns the outline, then
on-device patch tracking keeps the circles on the marks.

See the project README for a training outline.
