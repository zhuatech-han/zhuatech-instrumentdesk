package cn.zhuatech.instrumentdesk;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class RulesTest {
  Map<String, Object> row(String start, String end) {
    return Map.of("opening", start, "closing", end, "project", 1, "customer", 3);
  }

  @Test
  void boundary() {
    assertFalse(Book.overlaps("08:00", "09:00", "09:00", "10:00"));
  }

  @Test
  void intersect() {
    assertTrue(Book.overlaps("08:00", "09:01", "09:00", "10:00"));
  }

  @Test
  void sweep() {
    assertEquals(
        1, Book.left(List.of(row("09:00", "09:30"), row("09:30", "10:00")), 540, 600, 2, 2, 1, 2));
  }

  @Test
  void conflict() {
    assertEquals(
        0, Book.left(List.of(row("09:00", "09:31"), row("09:30", "10:00")), 540, 600, 2, 2, 2, 2));
  }

  @Test
  void own() {
    assertEquals(0, Book.left(List.of(row("09:00", "09:30")), 540, 600, 2, 2, 1, 3));
  }

  @Test
  void cap() {
    assertEquals(0, Book.left(List.of(row("09:00", "09:30")), 540, 600, 3, 1, 1, 4));
  }

  @Test
  void rounded() {
    assertEquals(501, Book.rate(1001, 50));
  }

  @Test
  void cents() {
    assertEquals(19, Rules.money("0.19"));
    assertThrows(Problem.class, () -> Rules.money("1.119"));
  }

  @Test
  void length() {
    assertThrows(Problem.class, () -> Rules.password("short"));
  }

  @Test
  void badClock() {
    assertThrows(Problem.class, () -> Book.clock(Map.of("v", "24:00"), "v"));
  }
}
