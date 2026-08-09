/// Bandingkan dua byte slice dalam waktu konstan (tidak short-circuit di ketidakcocokan byte
/// pertama) — dipakai untuk membandingkan signature/secret supaya tidak bocor lewat timing attack.
pub fn constant_time_eq(a: &[u8], b: &[u8]) -> bool {
    if a.len() != b.len() {
        return false;
    }
    let mut diff: u8 = 0;
    for (x, y) in a.iter().zip(b.iter()) {
        diff |= x ^ y;
    }
    diff == 0
}
