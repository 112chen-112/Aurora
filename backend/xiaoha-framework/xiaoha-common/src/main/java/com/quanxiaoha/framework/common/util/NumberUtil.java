package com.quanxiaoha.framework.common.util;
import java.math.RoundingMode;
import java.text.DecimalFormat;

public class NumberUtil {

    public static String formatNumberString(long number)
    {
        if(number<10000)
        {
            return String.valueOf(number);
        } else if (number<=100000000) {
            double r = number/10000.0;
            DecimalFormat df = new DecimalFormat("#.#");
            df.setRoundingMode(RoundingMode.DOWN);
            String f = df.format(r);
            return f+"万";

        }else {
            return "9999万";
        }
    }
}
