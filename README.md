# Viewport Speech

Kotlin/JVM utilities for reading a moving screen aloud. A screen reader often sees the last few lines from one screen again after a scroll. This library can remove that overlap or track the visible range of a stable document. It runs locally and needs only the Kotlin standard library at runtime.

[中文说明](#中文说明) · [MIT](LICENSE)

## Choose the input you have

| Input | Use | How it works |
| --- | --- | --- |
| OCR lines with no stable offsets | ScrollDelta | Compares the previous suffix with the current prefix |
| One document with stable offsets | ReadingCursor | Emits the newly exposed text and its positions |
| A queue of fragments after a scroll | SpeechSlice.visible | Clips each pending fragment to the current screen |

### OCR frames

~~~kotlin
import io.github.lingyun34.viewport.ScrollDelta

val delta = ScrollDelta()
println(delta.advance(listOf("North trail", "The cedar bridge")))
// [North trail, The cedar bridge]
println(delta.advance(listOf("The cedar bridge", "Turn left")))
// [Turn left]
println(delta.advance(listOf("The cedar bridge", "Turn left")))
// []
~~~

Use one instance per stream. Input items represent individual lines. The default trims outer whitespace from each line, drops blank lines and compares the remaining text exactly, including interior spaces and line breaks. A full repeat is suppressed even below the default threshold of eight Unicode code points. An empty frame leaves the last nonblank frame intact.

For reflowing OCR, try `ScrollDelta(minOverlap = 10, ignoreWhitespace = true)`. This skips Unicode spaces and newlines in the comparison only. It can conflate words with different spacing. Matching takes linear time in the combined text length. Identical text at a page boundary may be intentional. Call `reset()` on navigation, replay or a change of document.

### Stable documents

~~~kotlin
import io.github.lingyun34.viewport.ReadingCursor

val reader = ReadingCursor("alpha beta alpha")
val first = reader.expose(0, 10)            // [(0, "alpha beta")]
val next = reader.expose(6, 16)             // [(11, "alpha")]
val pending = first.mapNotNull { it.visible(6, 16) }
// [(6, "beta")]
~~~

All document ranges use Kotlin string offsets (UTF-16 units), with the end excluded. Each slice refers to an exact substring. The cursor skips image placeholders (U+FFFC) and trims whitespace at chunk boundaries. It prefers sentence breaks within a 96-unit budget. Set `maxUnits` to at least 2. Cuts are moved inward to avoid half of a surrogate pair. Combining characters and multi-code-point emoji may still split.

A cursor tracks exposure, not audio completion. A forward jump skips the gap. Backward scrolling will not replay prior text until you call `reset(offset)`. Create a new cursor when the document changes. Serialize calls on each instance. This library takes text as input. Your application provides OCR, screen access and speech output.

## Build and test

Use JDK 17 or newer and Maven 3.9. Run these commands in the repository root.

~~~sh
mvn clean verify
mvn install
~~~

The first command compiles the code, runs the JUnit suite and creates a JAR in `target/`. The second installs it in your local Maven repository. To use it in another Kotlin project on the same machine, add this dependency after installation.

~~~xml
<dependency>
  <groupId>io.github.lingyun34</groupId>
  <artifactId>viewport-speech</artifactId>
  <version>0.1.0</version>
</dependency>
~~~

## 中文说明

滚动阅读时，下一屏经常保留上一屏的几行。这个库可以从连续两屏文字中提取新增内容。它只接收文字，不需要联网或读取设备画面。

- **只有 OCR 文字时**，按屏调用 ScrollDelta.advance。默认只跳过完全相同的连续画面，或上一屏末尾与下一屏开头至少 8 个码点的精确重叠。空白帧不清空状态。换页或主动重读时调用 reset。
- **有原文位置时**，用 ReadingCursor.expose 传入可见范围。起点包含在内，终点不包含，单位是 UTF-16。向前跳读会略过中间内容。光标只记录已显示的位置，播放进度应另行保存。
- **朗读队列有残留时**，用 SpeechSlice.visible 裁出当前仍可见的部分。完整表情的代理对不会被切成两半，多个码点组成的复杂表情仍可能拆开。

在 JDK 17 以上和 Maven 3.9 环境执行 `mvn clean verify` 即可编译并运行测试。欢迎用虚构文字提交可复现的问题，请勿附带私人聊天、截图、密钥或真实订单信息。
