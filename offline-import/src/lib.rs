//! Offline timetable inference. No allocator, filesystem, network or Android dependencies.
//! A sheet is a sequence of BE u16 row, column, height, width, byte length and UTF-8 bytes.
#![cfg_attr(not(test), no_std)]

#[cfg(not(test))]
#[panic_handler]
fn fail_closed(_: &core::panic::PanicInfo) -> ! {
    unsafe extern "C" {
        fn abort() -> !;
    }
    // Never unwind across the native boundary.
    unsafe { abort() }
}

const SIDE: usize = 256;
const WORDS: usize = 12;
const LIMIT: usize = 1_048_576;

#[derive(Clone, Copy)]
struct Cell<'a> {
    row: usize,
    col: usize,
    height: usize,
    width: usize,
    text: &'a str,
}

fn scan<'a>(mut bytes: &'a [u8], mut visit: impl FnMut(Cell<'a>) -> Option<()>) -> Option<()> {
    let mut count = 0;
    while !bytes.is_empty() {
        let head = bytes.get(..10)?;
        let field = |n| u16::from_be_bytes([head[n], head[n + 1]]) as usize;
        let (row, col, height, width, len) = (field(0), field(2), field(4), field(6), field(8));
        count += 1;
        if count > 8192
            || height == 0
            || width == 0
            || row + height > SIDE
            || col + width > SIDE
            || len > 4096
        {
            return None;
        }
        let text = core::str::from_utf8(bytes.get(10..10 + len)?).ok()?.trim();
        visit(Cell {
            row,
            col,
            height,
            width,
            text,
        })?;
        bytes = bytes.get(10 + len..)?;
    }
    Some(())
}

fn weekday(s: &str) -> Option<i32> {
    let s = s
        .strip_prefix("星期")
        .or_else(|| s.strip_prefix('周'))
        .or_else(|| s.strip_prefix("礼拜"))?;
    Some(match s {
        "一" | "1" => 1,
        "二" | "2" => 2,
        "三" | "3" => 3,
        "四" | "4" => 4,
        "五" | "5" => 5,
        "六" | "6" => 6,
        "七" | "日" | "天" | "7" => 7,
        _ => return None,
    })
}
fn number(s: &str) -> Option<i32> {
    let s = s.trim();
    if s.len() > 2 || !s.bytes().all(|c| c.is_ascii_digit()) {
        return None;
    }
    s.parse().ok().filter(|v| (1..=30).contains(v))
}
fn span(s: &str) -> Option<(i32, i32)> {
    let s = s
        .trim()
        .trim_start_matches('第')
        .trim_end_matches("小节")
        .trim_end_matches('节');
    let mut it = s.split(['-', '~', '至', '—', '～', '–']);
    let a = number(it.next()?)?;
    let b = if let Some(end) = it.next() {
        number(end)?
    } else {
        a
    };
    (a <= b && it.next().is_none()).then_some((a, b))
}
fn periods(s: &str) -> Option<(i32, i32)> {
    let text = s.trim().trim_start_matches('第').trim_end_matches('节');
    if text.contains([',', '，', '、']) {
        let mut parts = text.split([',', '，', '、']);
        let first = number(parts.next()?)?;
        let mut last = first;
        for part in parts {
            let next = number(part)?;
            if next != last + 1 {
                return None;
            }
            last = next;
        }
        return Some((first, last));
    }
    span(s)
}

fn weeks(s: &str) -> Option<i32> {
    let mut mask = 0i32;
    for part in s.split([',', '，', '、']) {
        let mut part = part.trim();
        let mut odd = None;
        for (suffix, flag) in [
            ("(单周)", true),
            ("（单周）", true),
            ("(双周)", false),
            ("（双周）", false),
            ("(单)", true),
            ("（单）", true),
            ("单周", true),
            ("(双)", false),
            ("（双）", false),
            ("双周", false),
        ] {
            if let Some(rest) = part.strip_suffix(suffix) {
                part = rest;
                odd = Some(flag);
                break;
            }
        }
        let part = part.trim_end_matches('周').trim_start_matches('第');
        if part.contains('节') {
            return None;
        }
        let (a, b) = span(part)?;
        for w in a..=b {
            if odd.is_none() || odd == Some(w % 2 == 1) {
                mask |= 1 << (w - 1);
            }
        }
    }
    (mask != 0).then_some(mask)
}

fn label<'a>(s: &'a str, prefixes: &[&str]) -> Option<&'a str> {
    let (k, v) = s.split_once([':', '：'])?;
    (prefixes.contains(&k.trim()) && !v.trim().is_empty()).then_some(v.trim())
}

// Unknown/ambiguous fields are reported, never silently assigned all semester.
fn course(s: &str, slot_range: (i32, i32)) -> Option<(i32, [&str; 3])> {
    let mut fields = [""; 3];
    let mut mask = None;
    for line in s
        .split(['\n', '\r', '|', ';', '；'])
        .map(str::trim)
        .filter(|x| !x.is_empty())
    {
        // Some systems repeat the period range after the weeks. Never
        // override a conflicting grid position with the embedded one.
        let line = if let Some((prefix, tail)) = line.split_once(['[', '【']) {
            if !prefix.contains('周')
                || !tail.ends_with([']', '】'])
                || periods(tail.trim_end_matches([']', '】']))? != slot_range
            {
                return None;
            }
            prefix.trim()
        } else {
            line
        };
        let slot;
        let text;
        if let Some(v) = label(line, &["周次", "上课周次", "教学周", "上课时间"]) {
            if mask.is_some() {
                return None;
            }
            mask = Some(weeks(v)?);
            continue;
        } else if line.contains('周') && weeks(line).is_some() {
            if mask.is_some() {
                return None;
            }
            mask = weeks(line);
            continue;
        } else if let Some(v) = label(line, &["教师", "老师", "任课教师", "上课教师"]) {
            slot = 1;
            text = v;
        } else if let Some(v) = label(line, &["教室", "地点", "上课地点"]) {
            slot = 2;
            text = v;
        } else if let Some(v) = label(line, &["课程", "课程名", "课程名称"]) {
            slot = 0;
            text = v;
        } else {
            if line.contains([':', '：'])
                || (line.contains('周') && line.chars().any(|c| c.is_ascii_digit()))
            {
                return None;
            }
            slot = fields.iter().position(|x| x.is_empty())?;
            text = line;
        }
        if !fields[slot].is_empty() || text.len() > 512 {
            return None;
        }
        fields[slot] = text;
    }
    if fields[0].is_empty() {
        return None;
    }
    Some((mask?, fields))
}

fn analyze(bytes: &[u8], output: &mut [i32]) -> Option<usize> {
    if bytes.len() > LIMIT {
        return None;
    }
    let mut rows = [0u8; SIDE];
    let mut cols = [0u8; SIDE];
    scan(bytes, |c| {
        if let Some(day) = weekday(c.text) {
            rows[c.row] |= 1 << day;
            cols[c.col] |= 1 << day;
        }
        Some(())
    })?;
    let axis = |a: &[u8]| {
        a.iter()
            .enumerate()
            .max_by_key(|(_, v)| v.count_ones())
            .map(|(i, v)| (i, v.count_ones()))
    };
    let (r, rc) = axis(&rows)?;
    let (c, cc) = axis(&cols)?;
    if rc.max(cc) < 2 || rc == cc {
        return Some(0);
    }
    let sideways = cc > rc;
    let header = if sideways { c } else { r };
    // Two equally strong headers can describe different timetables. Picking the
    // last silently discards the first block and its courses.
    let candidates = if sideways { &cols } else { &rows };
    if candidates.iter().filter(|v| v.count_ones() == rc.max(cc)).count() != 1 {
        return Some(0);
    }
    let orient = |v: Cell<'_>| {
        if sideways {
            (v.col, v.row, v.width, v.height)
        } else {
            (v.row, v.col, v.height, v.width)
        }
    };
    let mut days = [0; SIDE];
    let mut first = SIDE;
    scan(bytes, |v| {
        let (i, j, _, width) = orient(v);
        if i == header {
            if let Some(day) = weekday(v.text) {
                days[j..j + width].fill(day);
                first = first.min(j);
            }
        }
        Some(())
    })?;
    let mut slots = [(0, 0); SIDE];
    scan(bytes, |v| {
        let (i, j, height, _) = orient(v);
        if i > header && j < first {
            if let Some(p) = periods(v.text) {
                for slot in &mut slots[i..i + height] {
                    // Multiple candidate period columns must agree.
                    *slot = if *slot == (0, 0) || *slot == p { p } else { (-1, -1) };
                }
            }
        }
        Some(())
    })?;
    let mut used = 0;
    scan(bytes, |v| {
        let (i, j, height, width) = orient(v);
        if i <= header || days[j] == 0 || v.text.is_empty() {
            return Some(());
        }
        let row = output.get_mut(used..used + WORDS)?;
        used += WORDS;
        row.fill(0);
        row[0] = v.row as i32;
        row[1] = v.col as i32;
        let begin = slots[i].0;
        let end = slots[i + height - 1].1;
        if begin <= 0 || end < begin || days[j..j + width].iter().any(|&d| d != days[j]) {
            return Some(());
        }
        for pair in slots[i..i + height].windows(2) {
            if pair[0] != pair[1] && pair[0].1 + 1 != pair[1].0 {
                return Some(());
            }
        }
        if let Some((mask, fields)) = course(v.text, (begin, end)) {
            row[2..6].copy_from_slice(&[days[j], begin, end, mask]);
            for (n, s) in fields.iter().enumerate() {
                if !s.is_empty() {
                    row[6 + 2 * n] = (s.as_ptr() as usize - bytes.as_ptr() as usize) as i32;
                    row[7 + 2 * n] = s.len() as i32;
                }
            }
        }
        Some(())
    })?;
    Some(used)
}

/// # Safety
/// JNI shim supplies two independent, aligned buffers of the indicated lengths.
/// Both are borrowed only during this call. No pointers are returned to the JVM.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn infer_sheet(
    data: *const u8,
    size: usize,
    out: *mut i32,
    words: usize,
) -> i32 {
    if data.is_null() || out.is_null() || size > LIMIT || words > 8192 * WORDS {
        return -1;
    }
    let bytes = unsafe { core::slice::from_raw_parts(data, size) };
    let output = unsafe { core::slice::from_raw_parts_mut(out, words) };
    analyze(bytes, output).map_or(-1, |n| n as i32)
}

#[cfg(test)]
mod tests {
    use super::*;
    fn sheet(transpose: bool) -> Vec<u8> {
        let mut b = vec![];
        for (mut row, mut col, mut h, mut w, s) in [
            (0u16, 1, 1, 1, "星期一"),
            (0, 2, 1, 1, "周二"),
            (1, 0, 1, 1, "第1节"),
            (2, 0, 1, 1, "第2节"),
            (
                1,
                1,
                2,
                1,
                "课程：数学\n任课教师：王老师\n教室：A101\n1-6周(单)",
            ),
            (1, 2, 1, 1, "未注明周次"),
        ] {
            if transpose {
                core::mem::swap(&mut row, &mut col);
                core::mem::swap(&mut h, &mut w);
            }
            for n in [row, col, h, w, s.len() as u16] {
                b.extend(n.to_be_bytes());
            }
            b.extend(s.as_bytes());
        }
        b
    }
    #[test]
    fn both_directions_and_merged_cells() {
        for side in [true, false] {
            let b = sheet(side);
            let mut o = [0; 24];
            assert_eq!(analyze(&b, &mut o), Some(24));
            assert_eq!(&o[2..6], &[1, 1, 2, 21]);
            assert_eq!(&b[o[6] as usize..][..o[7] as usize], "数学".as_bytes());
            assert_eq!(o[14], 0);
        }
    }
    #[test]
    fn ambiguous_header_or_conflicting_period_columns_do_not_guess() {
        let mut bytes = sheet(false);
        for (col, day) in [(1u16, "周二"), (2, "周三")] {
            for n in [4u16, col, 1, 1, day.len() as u16] {
                bytes.extend(n.to_be_bytes());
            }
            bytes.extend(day.as_bytes());
        }
        assert_eq!(analyze(&bytes, &mut [0; 24]), Some(0));

        let mut bytes = Vec::new();
        for (row, col, text) in [(0u16, 2u16, "周一"), (0, 3, "周二"), (1, 0, "1节"),
            (1, 1, "3节"), (1, 2, "数学|1-8周")] {
            for n in [row, col, 1, 1, text.len() as u16] {
                bytes.extend(n.to_be_bytes());
            }
            bytes.extend(text.as_bytes());
        }
        let mut output = [0; WORDS];
        assert_eq!(analyze(&bytes, &mut output), Some(WORDS));
        assert_eq!(output[2], 0);
    }

    #[test]
    fn bad_records_are_bounded() {
        let b = sheet(false);
        for i in 0..b.len() {
            let _ = analyze(&b[..i], &mut [0; 24]);
        }
        assert!(analyze(&b, &mut [0; 11]).is_none());
        assert!(analyze(&[255; 100], &mut [0; 24]).is_none());
    }
    #[test]
    fn explicit_periods_must_match_the_grid() {
        assert_eq!(periods("第1，2节"), Some((1, 2)));
        assert_eq!(periods("1,3节"), None);
        let text = "物理|上课时间：2-8周（双周）[1-2节]|教师：张老师|地点：B1";
        assert_eq!(course(text, (1, 2)), Some((170, ["物理", "张老师", "B1"])));
        assert!(course(text, (3, 4)).is_none());
    }
    #[test]
    fn week_ranges() {
        assert_eq!(weeks("第1-6周（双），9周"), Some(298));
        assert_eq!(weeks("30周"), Some(1 << 29));
        for s in ["0周", "31周", "7-1周", "1-3-5周", ""] {
            assert_eq!(weeks(s), None);
        }
        assert!(course("数学|1-2周|3-4周", (1, 2)).is_none());
    }
}
