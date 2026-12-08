package com.daymate.backend.tasks;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public class TaskPromptParser {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_DESCRIPTION_LENGTH = 1000;

    private static final Map<String, Integer> PERSIAN_NUMBER_WORDS = createPersianNumberWords();
    private static final Map<String, Double> PERSIAN_AMOUNT_WORDS = createPersianAmountWords();
    private static final Map<String, DayOfWeek> WEEKDAY_KEYWORDS = createWeekdayKeywords();
    private static final Map<String, Integer> PERSIAN_MONTHS = createPersianMonths();

    private static final String AMOUNT_TOKEN =
            "(?:\\d+(?:[./]\\d+)?|یک|یه|دو|سه|چهار|پنج|شش|شیش|هفت|هشت|نه|ده|یازده|دوازده|سیزده|چهارده|پانزده|پونزده|شانزده|شونزده|هفده|هجده|نوزده|بیست|سی|نیم|نصف|چند)";

    private static final Pattern RELATIVE_COMPOUND_FA = Pattern.compile(
            "(?:تا\\s+|برای\\s+|تا\\s+حدود\\s+|حدود\\s+)?"
                    + "(" + AMOUNT_TOKEN + ")"
                    + "(?:\\s*و\\s*(نیم|نصف))?"
                    + "\\s*(روز|هفته|ماه|سال)"
                    + "(?:\\s*و\\s*(نیم|نصف|(" + AMOUNT_TOKEN + ")(?:\\s*(روز|هفته|ماه|سال))?))?"
                    + "(?:\\s*(?:دیگر|دیگه|بعد|آینده|پیش\\s+رو))?");

    private static final Pattern RELATIVE_COMPOUND_EN = Pattern.compile(
            "\\bin\\s+(\\d+(?:\\.\\d+)?)\\s+(days?|weeks?|months?|years?)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern RELATIVE_HOURS_FA = Pattern.compile(
            "(?:تا\\s+)?(" + AMOUNT_TOKEN + ")(?:\\s*و\\s*(نیم|نصف))?\\s*ساعت\\s*(?:دیگر|دیگه|بعد)");

    private static final Pattern ISO_DATE_PATTERN = Pattern.compile(
            "\\b(20\\d{2})-(\\d{1,2})-(\\d{1,2})\\b");
    private static final Pattern JALALI_DATE_PATTERN = Pattern.compile(
            "\\b(1[34]\\d{2})[/\\-](\\d{1,2})[/\\-](\\d{1,2})\\b");
    private static final Pattern DAY_MONTH_FA_PATTERN = Pattern.compile(
            "(?:تاریخ\\s+|روز\\s+)?(\\d{1,2})\\s*(فروردین|اردیبهشت|خرداد|تیر|مرداد|شهریور|مهر|آبان|آذر|دی|بهمن|اسفند)");

    private static final Pattern CLOCK_WITH_COLON = Pattern.compile(
            "(?:در\\s+|تا\\s+|حوالی\\s+|حدود\\s+|راس\\s+)?(?:ساعت\\s+|at\\s+)?"
                    + "(?<!\\d)(\\d{1,2}):(\\d{2})"
                    + "(?:\\s*(صبح|بامداد|ظهر|بعدازظهر|بعد\\s+از\\s+ظهر|عصر|غروب|شب|am|pm))?",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern PERSIAN_TIME_PHRASE = Pattern.compile(
            "(?:در\\s+|تا\\s+|حوالی\\s+|حدود\\s+|راس\\s+)?ساعت\\s+"
                    + "(\\d{1,2}|[\\p{IsArabic}]+(?:\\s+و\\s+[\\p{IsArabic}]+)?)"
                    + "(?:\\s*(?:و\\s+(نیم|ربع|(\\d{1,2}|[\\p{IsArabic}]+)\\s*دقیقه)|الا\\s+ربع))?"
                    + "(?:\\s*(صبح|بامداد|ظهر|بعدازظهر|بعد\\s+از\\s+ظهر|عصر|غروب|شب))?");

    private static final Pattern PERSIAN_BARE_HOUR_MERIDIEM = Pattern.compile(
            "(?:در\\s+|تا\\s+|حوالی\\s+|حدود\\s+)?(?<!\\d)(\\d{1,2})\\s*"
                    + "(صبح|بامداد|ظهر|بعدازظهر|بعد\\s+از\\s+ظهر|عصر|غروب|شب)");

    private static final Pattern ENGLISH_TIME_PHRASE = Pattern.compile(
            "\\b(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern ENGLISH_AT_HOUR = Pattern.compile(
            "\\bat\\s+(\\d{1,2})\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern EXPLICIT_PRIORITY_PHRASE = Pattern.compile(
            "(?:با\\s+)?اولویت\\s*(?:خیلی\\s+|بسیار\\s+)?(بالا|زیاد|مهم|متوسط|معمولی|کم|پایین)(?:ی|ه|ست|است)?(?:\\s+(?:داره|دارد|هست|است))?");

    private static final Pattern COLLOQUIAL_HIGH_PRIORITY_PHRASE = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:(?:خیلی|بسیار|فوق\\s*العاده|واقعا|واقعاً|شدیدا|شدیداً)\\s+)?"
                    + "(?:فوری|ضروری|حیاتی|مهم|اورژانسی)(?:ه|ست|است|تر|ترین)?(?![\\p{L}\\p{N}])"
                    + "|\\b(?:urgent|critical|asap|high\\s+priority|very\\s+important)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern COLLOQUIAL_LOW_PRIORITY_PHRASE = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:کم\\s+اهمیت|اولویت\\s+کم|اولویت\\s+پایین|معمولی|عادی)(?:ه|ست|است)?(?![\\p{L}\\p{N}])"
                    + "|\\b(?:low\\s+priority)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern CATEGORY_MARKER_PHRASE = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:در\\s+)?دسته(?:\\s*بندی)?\\s+(?:کاری|شخصی|سلامتی)(?![\\p{L}\\p{N}])");

    private static final List<String> LEADING_FILLERS = List.of(
            "سلام", "لطفاً", "لطفا", "قراره", "قرار هست", "قرار است",
            "می‌خواهم", "میخواهم", "می‌خوام", "میخوام",
            "باید", "حتماً", "حتما", "فکر کنم", "یادم بنداز", "اصلا یادم نره", "یادم نره",
            "یادآوری کن", "یادآوری",
            "یک تسک بساز برای", "یه تسک بساز برای", "یک کار بساز برای", "یه کار بساز برای",
            "تسک بساز برای", "تسک جدید برای", "اضافه کن", "ثبت کن", "بساز",
            "یک", "یه", "برای", "تا", "توی", "تو", "در", "که");

    private static final List<String> TRAILING_FILLERS = List.of(
            "رو برام ثبت کن", "را برام ثبت کن", "برام ثبت کن", "رو ثبت کن", "را ثبت کن", "ثبت کن",
            "رو اضافه کن", "را اضافه کن", "اضافه کن", "برام بساز", "بساز",
            "باید انجام بدم", "انجام بدم", "انجام بده", "باید انجام بشه", "انجام بشه",
            "داریم", "دارم", "داره", "دارد", "می‌باشد", "است", "هست", "باشه", "بشه", "رو", "را");

    public ParsedTaskPrompt parse(String rawPrompt, LocalDate today) {
        if (rawPrompt == null || rawPrompt.trim().isEmpty()) {
            throw new TaskValidationException("prompt", "متن پرامپت را وارد کنید.");
        }

        String normalized = normalizeText(rawPrompt);
        String working = " " + normalized + " ";

        PriorityMatch priorityMatch = extractPriority(working);
        if (priorityMatch.matchedFragment() != null) {
            working = removeFragment(working, priorityMatch.matchedFragment());
        }

        DateMatch dateMatch = extractDate(working, today);
        if (dateMatch.matchedFragment() != null) {
            working = removeFragment(working, dateMatch.matchedFragment());
        }

        TimeMatch timeMatch = extractTime(working);
        if (timeMatch.matchedFragment() != null) {
            working = removeFragment(working, timeMatch.matchedFragment());
        }

        CategoryMatch categoryMatch = extractCategory(working);
        if (categoryMatch.matchedFragment() != null) {
            working = removeFragment(working, categoryMatch.matchedFragment());
        }

        String cleanedTitle = cleanTitle(working, rawPrompt.trim());
        LocalDate dueDate = dateMatch.date() != null
                ? dateMatch.date()
                : (timeMatch.daysOffset() > 0 ? today.plusDays(timeMatch.daysOffset()) : today);
        String schedule = resolveSchedule(dueDate, today);

        TaskPriority priority = priorityMatch.priority();
        if (priority == null) {
            priority = containsAny(normalized, "امتحان", "آزمون", "مصاحبه", "دفاع", "exam", "interview")
                    ? TaskPriority.HIGH
                    : TaskPriority.MEDIUM;
        }

        TaskCategory category = categoryMatch.category() != null
                ? categoryMatch.category()
                : TaskCategory.WORK;

        String description = truncate("ثبت‌شده از پرامپت: " + rawPrompt.trim(), MAX_DESCRIPTION_LENGTH);

        return new ParsedTaskPrompt(
                cleanedTitle,
                description,
                priority,
                category,
                dueDate,
                timeMatch.time(),
                schedule);
    }

    private DateMatch extractDate(String text, LocalDate today) {
        Matcher isoMatcher = ISO_DATE_PATTERN.matcher(text);
        if (isoMatcher.find()) {
            try {
                LocalDate parsed = LocalDate.of(
                        Integer.parseInt(isoMatcher.group(1)),
                        Integer.parseInt(isoMatcher.group(2)),
                        Integer.parseInt(isoMatcher.group(3)));
                return new DateMatch(parsed, isoMatcher.group());
            } catch (RuntimeException ignored) {
            }
        }

        Matcher jalaliMatcher = JALALI_DATE_PATTERN.matcher(text);
        if (jalaliMatcher.find()) {
            try {
                LocalDate parsed = jalaliToGregorian(
                        Integer.parseInt(jalaliMatcher.group(1)),
                        Integer.parseInt(jalaliMatcher.group(2)),
                        Integer.parseInt(jalaliMatcher.group(3)));
                return new DateMatch(parsed, jalaliMatcher.group());
            } catch (RuntimeException ignored) {
            }
        }

        Matcher dayMonthMatcher = DAY_MONTH_FA_PATTERN.matcher(text);
        if (dayMonthMatcher.find()) {
            int day = Integer.parseInt(dayMonthMatcher.group(1));
            Integer month = PERSIAN_MONTHS.get(dayMonthMatcher.group(2));
            if (month != null && day >= 1 && day <= 31) {
                int[] currentJalali = gregorianToJalali(today);
                int jy = currentJalali[0];
                if (month < currentJalali[1] || (month == currentJalali[1] && day < currentJalali[2])) {
                    jy += 1;
                }
                try {
                    return new DateMatch(jalaliToGregorian(jy, month, day), dayMonthMatcher.group());
                } catch (RuntimeException ignored) {
                }
            }
        }

        Matcher compoundFa = RELATIVE_COMPOUND_FA.matcher(text);
        if (compoundFa.find()) {
            Double primary = parseAmountToken(compoundFa.group(1));
            String preFraction = compoundFa.group(2);
            String unit = compoundFa.group(3);
            String postFraction = compoundFa.group(4);
            String postExtraAmount = compoundFa.group(5);
            String postExtraUnit = compoundFa.group(6);
            if (primary != null) {
                double daysDouble = primary * unitMultiplierDays(unit);
                if (preFraction != null) {
                    daysDouble += 0.5 * unitMultiplierDays(unit);
                }
                if (postFraction != null) {
                    if ("نیم".equals(postFraction) || "نصف".equals(postFraction)) {
                        daysDouble += 0.5 * unitMultiplierDays(unit);
                    } else if (postExtraAmount != null) {
                        Double extra = parseAmountToken(postExtraAmount);
                        if (extra != null) {
                            String extraUnit = postExtraUnit != null ? postExtraUnit : unit;
                            daysDouble += extra * unitMultiplierDays(extraUnit);
                        }
                    }
                }
                long days = Math.max(1L, Math.min(3650L, Math.round(daysDouble)));
                return new DateMatch(today.plusDays(days), compoundFa.group());
            }
        }

        Matcher compoundEn = RELATIVE_COMPOUND_EN.matcher(text);
        if (compoundEn.find()) {
            double amount = Double.parseDouble(compoundEn.group(1));
            String unit = compoundEn.group(2).toLowerCase(Locale.ROOT);
            double multiplier = unit.startsWith("week")
                    ? 7.0
                    : unit.startsWith("month")
                            ? 30.0
                            : unit.startsWith("year") ? 365.0 : 1.0;
            long days = Math.max(1L, Math.min(3650L, Math.round(amount * multiplier)));
            return new DateMatch(today.plusDays(days), compoundEn.group());
        }

        if (text.contains("پس فردا")) {
            return new DateMatch(today.plusDays(2), "پس فردا");
        }
        if (text.contains("day after tomorrow")) {
            return new DateMatch(today.plusDays(2), "day after tomorrow");
        }
        if (containsWord(text, "فردا")) {
            return new DateMatch(today.plusDays(1), "فردا");
        }
        if (containsWord(text, "tomorrow")) {
            return new DateMatch(today.plusDays(1), "tomorrow");
        }
        if (containsWord(text, "امروز")) {
            return new DateMatch(today, "امروز");
        }
        if (containsWord(text, "today")) {
            return new DateMatch(today, "today");
        }
        if (text.contains("هفته بعد") || text.contains("هفته آینده") || text.contains("هفته دیگه") || text.contains("next week")) {
            String token = text.contains("هفته بعد")
                    ? "هفته بعد"
                    : text.contains("هفته آینده")
                            ? "هفته آینده"
                            : text.contains("هفته دیگه") ? "هفته دیگه" : "next week";
            return new DateMatch(today.plusDays(7), token);
        }
        if (text.contains("ماه بعد") || text.contains("ماه آینده") || text.contains("ماه دیگه") || text.contains("next month")) {
            String token = text.contains("ماه بعد")
                    ? "ماه بعد"
                    : text.contains("ماه آینده")
                            ? "ماه آینده"
                            : text.contains("ماه دیگه") ? "ماه دیگه" : "next month";
            return new DateMatch(today.plusDays(30), token);
        }
        if (text.contains("آخر هفته") || text.contains("اخر هفته")) {
            String token = text.contains("آخر هفته") ? "آخر هفته" : "اخر هفته";
            return new DateMatch(today.with(TemporalAdjusters.nextOrSame(DayOfWeek.THURSDAY)), token);
        }

        for (Map.Entry<String, DayOfWeek> entry : WEEKDAY_KEYWORDS.entrySet()) {
            String dayToken = entry.getKey();
            Pattern pattern = Pattern.compile(
                    "(?:(?:این|روز)\\s+)?"
                            + Pattern.quote(dayToken)
                            + "(?:\\s+(?:هفته\\s+بعد|هفته\\s+آینده|هفته\\s+دیگه|آینده))?",
                    Pattern.CASE_INSENSITIVE);
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                String match = matcher.group();
                LocalDate resolved = today.with(TemporalAdjusters.nextOrSame(entry.getValue()));
                if (match.contains("بعد") || match.contains("آینده") || match.contains("دیگه")) {
                    resolved = resolved.plusWeeks(1);
                }
                return new DateMatch(resolved, match);
            }
        }

        return new DateMatch(null, null);
    }

    private TimeMatch extractTime(String text) {
        Matcher relativeHoursMatcher = RELATIVE_HOURS_FA.matcher(text);
        if (relativeHoursMatcher.find()) {
            Double hoursAmount = parseAmountToken(relativeHoursMatcher.group(1));
            if (hoursAmount != null) {
                double totalHours = hoursAmount + (relativeHoursMatcher.group(2) != null ? 0.5 : 0.0);
                long addMinutes = Math.round(totalHours * 60.0);
                LocalTime now = LocalTime.now().withSecond(0).withNano(0);
                int totalMins = now.getHour() * 60 + now.getMinute() + (int) addMinutes;
                int daysOffset = Math.floorDiv(totalMins, 24 * 60);
                int wrappedMinutes = Math.floorMod(totalMins, 24 * 60);
                return new TimeMatch(LocalTime.of(wrappedMinutes / 60, wrappedMinutes % 60), relativeHoursMatcher.group(), daysOffset);
            }
        }

        Matcher colonMatcher = CLOCK_WITH_COLON.matcher(text);
        if (colonMatcher.find()) {
            int hour = Integer.parseInt(colonMatcher.group(1));
            int minute = Integer.parseInt(colonMatcher.group(2));
            String meridiem = colonMatcher.group(3);
            if (hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59) {
                int adjustedHour = adjustHourForMeridiem(hour, meridiem);
                return new TimeMatch(LocalTime.of(adjustedHour, minute), colonMatcher.group(), 0);
            }
        }

        Matcher persianMatcher = PERSIAN_TIME_PHRASE.matcher(text);
        if (persianMatcher.find()) {
            Integer hour = parseHourToken(persianMatcher.group(1));
            if (hour != null && hour >= 0 && hour <= 24) {
                int minute = 0;
                String fullMatch = persianMatcher.group();
                String fraction = persianMatcher.group(2);
                String minuteToken = persianMatcher.group(3);
                String meridiem = persianMatcher.group(4);

                if (fullMatch.contains("الا ربع")) {
                    hour = (hour == 0 ? 23 : hour - 1);
                    minute = 45;
                } else if ("نیم".equals(fraction)) {
                    minute = 30;
                } else if ("ربع".equals(fraction)) {
                    minute = 15;
                } else if (minuteToken != null) {
                    Integer parsedMin = parseHourToken(minuteToken);
                    if (parsedMin != null && parsedMin >= 0 && parsedMin <= 59) {
                        minute = parsedMin;
                    }
                }

                if (hour == 24) {
                    hour = 0;
                }
                int adjustedHour = adjustHourForMeridiem(hour, meridiem);
                return new TimeMatch(LocalTime.of(adjustedHour, minute), fullMatch, 0);
            }
        }

        Matcher bareMeridiemMatcher = PERSIAN_BARE_HOUR_MERIDIEM.matcher(text);
        if (bareMeridiemMatcher.find()) {
            int hour = Integer.parseInt(bareMeridiemMatcher.group(1));
            String meridiem = bareMeridiemMatcher.group(2);
            if (hour >= 0 && hour <= 23) {
                int adjustedHour = adjustHourForMeridiem(hour, meridiem);
                return new TimeMatch(LocalTime.of(adjustedHour, 0), bareMeridiemMatcher.group(), 0);
            }
        }

        Matcher enMeridiemMatcher = ENGLISH_TIME_PHRASE.matcher(text);
        if (enMeridiemMatcher.find()) {
            int hour = Integer.parseInt(enMeridiemMatcher.group(1));
            int minute = enMeridiemMatcher.group(2) != null ? Integer.parseInt(enMeridiemMatcher.group(2)) : 0;
            String meridiem = enMeridiemMatcher.group(3);
            if (hour >= 1 && hour <= 12 && minute >= 0 && minute <= 59) {
                int adjusted = adjustHourForMeridiem(hour, meridiem);
                return new TimeMatch(LocalTime.of(adjusted, minute), enMeridiemMatcher.group(), 0);
            }
        }

        Matcher enAtMatcher = ENGLISH_AT_HOUR.matcher(text);
        if (enAtMatcher.find()) {
            int hour = Integer.parseInt(enAtMatcher.group(1));
            if (hour >= 0 && hour <= 23) {
                return new TimeMatch(LocalTime.of(hour, 0), enAtMatcher.group(), 0);
            }
        }

        if (containsWord(text, "نیمه شب") || containsWord(text, "نصف شب")) {
            String token = containsWord(text, "نیمه شب") ? "نیمه شب" : "نصف شب";
            return new TimeMatch(LocalTime.of(0, 0), token, 0);
        }
        if (containsWord(text, "ظهر")) {
            return new TimeMatch(LocalTime.of(12, 0), "ظهر", 0);
        }
        if (containsWord(text, "صبح")) {
            return new TimeMatch(LocalTime.of(9, 0), "صبح", 0);
        }
        if (containsWord(text, "غروب")) {
            return new TimeMatch(LocalTime.of(18, 30), "غروب", 0);
        }
        if (containsWord(text, "عصر")) {
            return new TimeMatch(LocalTime.of(17, 0), "عصر", 0);
        }
        if (containsWord(text, "شب")) {
            return new TimeMatch(LocalTime.of(20, 0), "شب", 0);
        }

        return new TimeMatch(null, null, 0);
    }

    private PriorityMatch extractPriority(String text) {
        Matcher explicitMatcher = EXPLICIT_PRIORITY_PHRASE.matcher(text);
        if (explicitMatcher.find()) {
            String level = explicitMatcher.group(1);
            TaskPriority priority = switch (level) {
                case "بالا", "زیاد", "مهم" -> TaskPriority.HIGH;
                case "کم", "پایین" -> TaskPriority.LOW;
                default -> TaskPriority.MEDIUM;
            };
            return new PriorityMatch(priority, explicitMatcher.group());
        }

        Matcher highMatcher = COLLOQUIAL_HIGH_PRIORITY_PHRASE.matcher(text);
        if (highMatcher.find()) {
            return new PriorityMatch(TaskPriority.HIGH, highMatcher.group());
        }

        Matcher lowMatcher = COLLOQUIAL_LOW_PRIORITY_PHRASE.matcher(text);
        if (lowMatcher.find()) {
            return new PriorityMatch(TaskPriority.LOW, lowMatcher.group());
        }

        return new PriorityMatch(null, null);
    }

    private CategoryMatch extractCategory(String text) {
        String marker = null;
        Matcher markerMatcher = CATEGORY_MARKER_PHRASE.matcher(text);
        if (markerMatcher.find()) {
            marker = markerMatcher.group();
        }

        if (containsAny(text, "سلامتی", "دکتر", "پزشک", "دندانپزشک", "بیمارستان", "کلینیک", "مطب", "دارو",
                "ورزش", "باشگاه", "بدنسازی", "فوتبال", "شنا", "پیاده روی", "دویدن", "چکاپ", "آزمایش",
                "روانشناس", "health", "doctor", "dentist", "gym", "workout")) {
            return new CategoryMatch(TaskCategory.HEALTH, marker);
        }

        if (containsAny(text, "شخصی", "خرید", "سوپرمارکت", "بازار", "خانه", "خونه", "تولد", "مهمانی", "مهمونی",
                "جشن", "خانواده", "دوست", "سفر", "مسافرت", "بلیت", "بلیط", "فیلم", "سینما", "کتاب", "مطالعه",
                "قبض", "اجاره", "personal", "shopping", "groceries", "buy", "home")) {
            return new CategoryMatch(TaskCategory.PERSONAL, marker);
        }

        if (containsAny(text, "کاری", "کار", "جلسه", "میتینگ", "پروژه", "گزارش", "ایمیل", "تماس", "ارائه",
                "امتحان", "آزمون", "کوییز", "کلاس", "دانشگاه", "درس", "تکلیف", "تمرین", "مصاحبه", "دفاع",
                "work", "meeting", "project", "report", "exam")) {
            return new CategoryMatch(TaskCategory.WORK, marker);
        }

        return new CategoryMatch(TaskCategory.WORK, marker);
    }

    private String cleanTitle(String candidate, String fallback) {
        String cleaned = candidate
                .replaceAll("[،,;؛.!؟?]+", " ")
                .replaceAll("\\s+", " ")
                .trim();

        boolean changed = true;
        while (changed && !cleaned.isEmpty()) {
            changed = false;
            for (String prefix : LEADING_FILLERS) {
                if (cleaned.equalsIgnoreCase(prefix)) {
                    cleaned = "";
                    changed = true;
                    break;
                }
                if (cleaned.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT) + " ")) {
                    cleaned = cleaned.substring(prefix.length()).trim();
                    changed = true;
                    break;
                }
            }
            if (changed) {
                continue;
            }
            for (String suffix : TRAILING_FILLERS) {
                if (cleaned.equalsIgnoreCase(suffix)) {
                    cleaned = "";
                    changed = true;
                    break;
                }
                if (cleaned.toLowerCase(Locale.ROOT).endsWith(" " + suffix.toLowerCase(Locale.ROOT))) {
                    cleaned = cleaned.substring(0, cleaned.length() - suffix.length()).trim();
                    changed = true;
                    break;
                }
            }
        }

        cleaned = cleaned.replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) {
            cleaned = fallback;
        }
        return truncate(cleaned, MAX_TITLE_LENGTH);
    }

    private double unitMultiplierDays(String unit) {
        return switch (unit) {
            case "هفته" -> 7.0;
            case "ماه" -> 30.0;
            case "سال" -> 365.0;
            default -> 1.0;
        };
    }

    private Double parseAmountToken(String rawToken) {
        if (rawToken == null) {
            return null;
        }
        String trimmed = rawToken.trim();
        if (trimmed.matches("\\d+(?:\\.\\d+)?")) {
            return Double.parseDouble(trimmed);
        }
        if (trimmed.matches("\\d+/\\d+")) {
            return Double.parseDouble(trimmed.replace('/', '.'));
        }
        return PERSIAN_AMOUNT_WORDS.get(trimmed);
    }

    private Integer parseHourToken(String token) {
        if (token == null) {
            return null;
        }
        String trimmed = token.trim();
        if (trimmed.matches("\\d+")) {
            return Integer.parseInt(trimmed);
        }
        return PERSIAN_NUMBER_WORDS.get(trimmed);
    }

    private int adjustHourForMeridiem(int hour, String rawMeridiem) {
        if (rawMeridiem == null || rawMeridiem.isBlank()) {
            return hour;
        }
        String meridiem = rawMeridiem.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (meridiem.equals("صبح") || meridiem.equals("بامداد") || meridiem.equals("am")) {
            return hour == 12 ? 0 : hour;
        }
        if (meridiem.equals("شب") && hour == 12) {
            return 0;
        }
        if (meridiem.equals("ظهر") && hour == 12) {
            return 12;
        }
        if ((meridiem.equals("عصر")
                || meridiem.equals("بعدازظهر")
                || meridiem.equals("بعد از ظهر")
                || meridiem.equals("غروب")
                || meridiem.equals("شب")
                || meridiem.equals("ظهر")
                || meridiem.equals("pm")) && hour < 12) {
            return hour + 12;
        }
        return hour;
    }

    private String resolveSchedule(LocalDate dueDate, LocalDate today) {
        if (!dueDate.isAfter(today)) {
            return "today";
        }
        if (dueDate.equals(today.plusDays(1))) {
            return "tomorrow";
        }
        return "week";
    }

    private String normalizeText(String raw) {
        StringBuilder builder = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch >= '\u06F0' && ch <= '\u06F9') {
                builder.append((char) ('0' + (ch - '\u06F0')));
            } else if (ch >= '\u0660' && ch <= '\u0669') {
                builder.append((char) ('0' + (ch - '\u0660')));
            } else if (ch == '\u066B' || ch == '\u066C') {
                builder.append('.');
            } else if (ch == '\u064A') {
                builder.append('\u06CC');
            } else if (ch == '\u0643') {
                builder.append('\u06A9');
            } else if (ch == '\u200C') {
                builder.append(' ');
            } else {
                builder.append(ch);
            }
        }
        return builder.toString().replaceAll("\\s+", " ").trim();
    }

    private String removeFragment(String text, String fragment) {
        return text.replaceFirst(Pattern.quote(fragment), " ").replaceAll("\\s+", " ");
    }

    private boolean containsWord(String text, String word) {
        return text.contains(" " + word + " ")
                || text.startsWith(word + " ")
                || text.endsWith(" " + word);
    }

    private boolean containsAny(String text, String... keywords) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String keyword : keywords) {
            if (lower.contains(keyword.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength).trim();
    }

    private LocalDate jalaliToGregorian(int jy, int jm, int jd) {
        int[] daysInMonths = { 0, 31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29 };
        if (jm < 1 || jm > 12 || jd < 1 || jd > 31) {
            throw new IllegalArgumentException("Invalid Jalali date");
        }
        int jyBase = jy - 979;
        int gyBase = 1600;
        int jDayNo = 365 * jyBase + (jyBase / 33) * 8 + ((jyBase % 33 + 3) / 4);
        for (int i = 1; i < jm; i++) {
            jDayNo += daysInMonths[i];
        }
        jDayNo += jd - 1;
        int gDayNo = jDayNo + 79;

        int gYear = gyBase + 400 * (gDayNo / 146097);
        gDayNo %= 146097;

        boolean leap = true;
        if (gDayNo >= 36525) {
            gDayNo--;
            gYear += 100 * (gDayNo / 36524);
            gDayNo %= 36524;
            if (gDayNo >= 365) {
                gDayNo++;
            } else {
                leap = false;
            }
        }
        gYear += 4 * (gDayNo / 1461);
        gDayNo %= 1461;
        if (gDayNo >= 366) {
            leap = false;
            gDayNo--;
            gYear += gDayNo / 365;
            gDayNo %= 365;
        }
        int[] gregorianMonths = { 31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31 };
        int gm = 0;
        while (gm < 12 && gDayNo >= gregorianMonths[gm]) {
            gDayNo -= gregorianMonths[gm];
            gm++;
        }
        return LocalDate.of(gYear, gm + 1, gDayNo + 1);
    }

    private int[] gregorianToJalali(LocalDate date) {
        int gy = date.getYear() - 1600;
        int gm = date.getMonthValue() - 1;
        int gd = date.getDayOfMonth() - 1;
        int[] gregorianMonths = { 31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31 };
        int[] jalaliMonths = { 31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29 };

        int gDayNo = 365 * gy + (gy + 3) / 4 - (gy + 99) / 100 + (gy + 399) / 400;
        for (int i = 0; i < gm; i++) {
            gDayNo += gregorianMonths[i];
        }
        if (gm > 1 && ((gy % 4 == 0 && gy % 100 != 0) || gy % 400 == 0)) {
            gDayNo++;
        }
        gDayNo += gd;

        int jDayNo = gDayNo - 79;
        int jNp = jDayNo / 12053;
        jDayNo %= 12053;
        int jy = 979 + 33 * jNp + 4 * (jDayNo / 1461);
        jDayNo %= 1461;
        if (jDayNo >= 366) {
            jy += (jDayNo - 1) / 365;
            jDayNo = (jDayNo - 1) % 365;
        }
        int jm = 0;
        while (jm < 11 && jDayNo >= jalaliMonths[jm]) {
            jDayNo -= jalaliMonths[jm];
            jm++;
        }
        return new int[] { jy, jm + 1, jDayNo + 1 };
    }

    private static Map<String, Integer> createPersianNumberWords() {
        Map<String, Integer> words = new LinkedHashMap<>();
        words.put("صفر", 0);
        words.put("یک", 1);
        words.put("یه", 1);
        words.put("دو", 2);
        words.put("سه", 3);
        words.put("چهار", 4);
        words.put("پنج", 5);
        words.put("شش", 6);
        words.put("شیش", 6);
        words.put("هفت", 7);
        words.put("هشت", 8);
        words.put("نه", 9);
        words.put("ده", 10);
        words.put("یازده", 11);
        words.put("دوازده", 12);
        words.put("سیزده", 13);
        words.put("چهارده", 14);
        words.put("پانزده", 15);
        words.put("پونزده", 15);
        words.put("شانزده", 16);
        words.put("شونزده", 16);
        words.put("هفده", 17);
        words.put("هجده", 18);
        words.put("نوزده", 19);
        words.put("بیست", 20);
        words.put("بیست و یک", 21);
        words.put("بیست و دو", 22);
        words.put("بیست و سه", 23);
        words.put("بیست و چهار", 24);
        words.put("سی", 30);
        words.put("چهل", 40);
        words.put("چهل و پنج", 45);
        words.put("پنجاه", 50);
        return words;
    }

    private static Map<String, Double> createPersianAmountWords() {
        Map<String, Double> amounts = new LinkedHashMap<>();
        createPersianNumberWords().forEach((word, value) -> amounts.put(word, value.doubleValue()));
        amounts.put("نیم", 0.5);
        amounts.put("نصف", 0.5);
        amounts.put("چند", 3.0);
        return amounts;
    }

    private static Map<String, DayOfWeek> createWeekdayKeywords() {
        Map<String, DayOfWeek> days = new LinkedHashMap<>();
        days.put("چهارشنبه", DayOfWeek.WEDNESDAY);
        days.put("چهار شنبه", DayOfWeek.WEDNESDAY);
        days.put("پنجشنبه", DayOfWeek.THURSDAY);
        days.put("پنج شنبه", DayOfWeek.THURSDAY);
        days.put("یکشنبه", DayOfWeek.SUNDAY);
        days.put("یک شنبه", DayOfWeek.SUNDAY);
        days.put("دوشنبه", DayOfWeek.MONDAY);
        days.put("دو شنبه", DayOfWeek.MONDAY);
        days.put("سه شنبه", DayOfWeek.TUESDAY);
        days.put("جمعه", DayOfWeek.FRIDAY);
        days.put("شنبه", DayOfWeek.SATURDAY);
        days.put("wednesday", DayOfWeek.WEDNESDAY);
        days.put("thursday", DayOfWeek.THURSDAY);
        days.put("saturday", DayOfWeek.SATURDAY);
        days.put("sunday", DayOfWeek.SUNDAY);
        days.put("monday", DayOfWeek.MONDAY);
        days.put("tuesday", DayOfWeek.TUESDAY);
        days.put("friday", DayOfWeek.FRIDAY);
        return days;
    }

    private static Map<String, Integer> createPersianMonths() {
        Map<String, Integer> months = new LinkedHashMap<>();
        months.put("فروردین", 1);
        months.put("اردیبهشت", 2);
        months.put("خرداد", 3);
        months.put("تیر", 4);
        months.put("مرداد", 5);
        months.put("شهریور", 6);
        months.put("مهر", 7);
        months.put("آبان", 8);
        months.put("آذر", 9);
        months.put("دی", 10);
        months.put("بهمن", 11);
        months.put("اسفند", 12);
        return months;
    }

    public record ParsedTaskPrompt(
            String title,
            String description,
            TaskPriority priority,
            TaskCategory category,
            LocalDate dueDate,
            LocalTime dueTime,
            String schedule) {
    }

    private record DateMatch(LocalDate date, String matchedFragment) {
    }

    private record TimeMatch(LocalTime time, String matchedFragment, int daysOffset) {
    }

    private record PriorityMatch(TaskPriority priority, String matchedFragment) {
    }

    private record CategoryMatch(TaskCategory category, String matchedFragment) {
    }
}
