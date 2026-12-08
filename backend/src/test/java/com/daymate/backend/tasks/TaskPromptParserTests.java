package com.daymate.backend.tasks;

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaskPromptParserTests {

    private final TaskPromptParser parser = new TaskPromptParser();
    private final LocalDate baseDate = LocalDate.of(2026, 12, 8); // Tuesday

    @Test
    void parsesExamTomorrowAtFourPrompt() {
        TaskPromptParser.ParsedTaskPrompt result = parser.parse(
                "فردا ساعت 4 امتحان دارم",
                baseDate);

        assertThat(result.title()).isEqualTo("امتحان");
        assertThat(result.dueDate()).isEqualTo(baseDate.plusDays(1));
        assertThat(result.dueTime()).isEqualTo(LocalTime.of(4, 0));
        assertThat(result.schedule()).isEqualTo("tomorrow");
        assertThat(result.priority()).isEqualTo(TaskPriority.HIGH);
        assertThat(result.category()).isEqualTo(TaskCategory.WORK);
    }

    @Test
    void parsesDecimalWeeksAndColloquialHighPriorityPrompt() {
        TaskPromptParser.ParsedTaskPrompt result = parser.parse(
                "برای 12.5 هفته دیگه جلسه کاری دارم خیلی مهمه",
                baseDate);

        assertThat(result.title()).isEqualTo("جلسه کاری");
        assertThat(result.dueDate()).isEqualTo(baseDate.plusDays(88));
        assertThat(result.schedule()).isEqualTo("week");
        assertThat(result.priority()).isEqualTo(TaskPriority.HIGH);
        assertThat(result.category()).isEqualTo(TaskCategory.WORK);
    }

    @Test
    void parsesWrittenMonthsAndHalfWithBareAfternoonTime() {
        TaskPromptParser.ParsedTaskPrompt result = parser.parse(
                "لطفا یادم بنداز دو ماه و نیم دیگه 4 عصر برم پیش دکتر قلب فوریه",
                baseDate);

        assertThat(result.title()).isEqualTo("برم پیش دکتر قلب");
        assertThat(result.dueDate()).isEqualTo(baseDate.plusDays(75));
        assertThat(result.dueTime()).isEqualTo(LocalTime.of(16, 0));
        assertThat(result.priority()).isEqualTo(TaskPriority.HIGH);
        assertThat(result.category()).isEqualTo(TaskCategory.HEALTH);
    }

    @Test
    void parsesAfternoonPersianWordsAndMinutes() {
        TaskPromptParser.ParsedTaskPrompt result = parser.parse(
                "پس‌فردا ساعت ۴ و نیم عصر مراجعه به دندان‌پزشک",
                baseDate);

        assertThat(result.title()).isEqualTo("مراجعه به دندان پزشک");
        assertThat(result.dueDate()).isEqualTo(baseDate.plusDays(2));
        assertThat(result.dueTime()).isEqualTo(LocalTime.of(16, 30));
        assertThat(result.schedule()).isEqualTo("week");
        assertThat(result.category()).isEqualTo(TaskCategory.HEALTH);
    }

    @Test
    void parsesWeekdayUrgentWorkPrompt() {
        TaskPromptParser.ParsedTaskPrompt result = parser.parse(
                "جمعه ساعت ۱۸:۱۵ جلسه فوری با تیم فنی",
                baseDate);

        assertThat(result.title()).isEqualTo("جلسه با تیم فنی");
        assertThat(result.dueDate()).isEqualTo(LocalDate.of(2026, 12, 11));
        assertThat(result.dueTime()).isEqualTo(LocalTime.of(18, 15));
        assertThat(result.priority()).isEqualTo(TaskPriority.HIGH);
        assertThat(result.category()).isEqualTo(TaskCategory.WORK);
    }

    @Test
    void parsesJalaliMonthDayAndLowPriorityPersonalPrompt() {
        TaskPromptParser.ParsedTaskPrompt result = parser.parse(
                "۲۵ آذر ساعت ۱۰ خرید کتاب با اولویت کم",
                baseDate);

        assertThat(result.title()).isEqualTo("خرید کتاب");
        assertThat(result.dueDate()).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(result.dueTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(result.priority()).isEqualTo(TaskPriority.LOW);
        assertThat(result.category()).isEqualTo(TaskCategory.PERSONAL);
    }

    @Test
    void parsesEnglishPersonalShoppingPrompt() {
        TaskPromptParser.ParsedTaskPrompt result = parser.parse(
                "Buy groceries tomorrow at 5:30 pm",
                baseDate);

        assertThat(result.title()).isEqualTo("Buy groceries");
        assertThat(result.dueDate()).isEqualTo(baseDate.plusDays(1));
        assertThat(result.dueTime()).isEqualTo(LocalTime.of(17, 30));
        assertThat(result.schedule()).isEqualTo("tomorrow");
        assertThat(result.category()).isEqualTo(TaskCategory.PERSONAL);
    }

    @Test
    void rejectsEmptyPrompt() {
        assertThatThrownBy(() -> parser.parse("   ", baseDate))
                .isInstanceOf(TaskValidationException.class);
    }
}
