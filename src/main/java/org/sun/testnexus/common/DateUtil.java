package org.sun.testnexus.common;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;


import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.joda.time.DateTime;
import org.joda.time.Days;
import org.joda.time.Hours;
import org.joda.time.Minutes;
import org.joda.time.Seconds;
import org.joda.time.format.DateTimeFormat;

public class DateUtil {

    /**
     * Return a future date from today based on the specified pattern.
     * @param pattern The pattern to format the date
     * @param plusNumOfDays The number of days to add to the current date
     * @return The formatted future date String.
     */
    public static String getFutureDatesFromToday(String pattern, int plusNumOfDays) {
        DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern(pattern);
        return getTodayDate().plusDays(plusNumOfDays).format(dateFormat);
    }


    /**
     * Return a past date from today based on the specified pattern.
     * @param pattern The pattern to format the date
     * @param minusNumOfDays
     * @return
     */
    public static String getPastDatesFromToday(String pattern, int minusNumOfDays) {
        DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern(pattern);
        return getTodayDate().minusDays(minusNumOfDays).format(dateFormat);
    }

    /**
     * Return the current date and time
     * @return
     */
    public static LocalDateTime getTodayDate() {
        LocalDateTime today = LocalDateTime.now();
        return today;
    }

    /**
     * Calculates the difference between two dates based on the specified units
     * @param dateStart
     * @param dateStop
     * @param pattern The pattern to format the date
     * @param diffType
     * @return
     */
    public static Integer getDateDifference(String dateStart, String dateStop, String pattern, DateDiff diffType) {
        SimpleDateFormat format = new SimpleDateFormat(pattern);


        Date d1 = null;
        Date d2 = null;


        try {
            d1 = format.parse(dateStart);
            d2 = format.parse(dateStop);
            DateTime dt1 = new DateTime(d1);
            DateTime dt2 = new DateTime(d2);


            switch (diffType) {
                case DAYS:
                    return Days.daysBetween(dt1, dt2).getDays();
                case HOURS:
                    return Hours.hoursBetween(dt1, dt2).getHours() % 24;
                case MINUTES:
                    return Minutes.minutesBetween(dt1, dt2).getMinutes() % 60;
                case SECONDS:
                    return Seconds.secondsBetween(dt1, dt2).getSeconds() % 60;
            }
        }
        catch (ParseException e) {
            e.printStackTrace();
        }
        return 0;
    }


    /**
     * Formats a date and time string from one pattern to another.
     * @param dateTime
     * @param currentPattern
     * @param requiredPattern
     * @return
     */


    public static String formatDateTimeToPattern(String dateTime, String currentPattern, String requiredPattern) {
        org.joda.time.format.DateTimeFormatter dateTimeFormatter = DateTimeFormat.forPattern(currentPattern);
        DateTime parseDateTime = dateTimeFormatter.parseDateTime(dateTime);
        org.joda.time.format.DateTimeFormatter requiredDateTimeFormat = DateTimeFormat.forPattern(requiredPattern);
        return requiredDateTimeFormat.print(parseDateTime);
    }
}

@RequiredArgsConstructor
@Getter
enum DateDiff {
    HOURS, MINUTES, SECONDS, DAYS;
}
