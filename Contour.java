package com.hezric.headphonebadge;

import static java.lang.Math.*;

final class Contour {
    static final int OFF=7;

    static double radius(int form,double t){
        double x=cos(t),y=sin(t);
        switch(form){
            case 0: return .85+.15*cos(4*t);
            case 1: return .86*pow(x*x*x*x+y*y*y*y,-.25);
            case 2:
                double n=2*PI/5,a=((t+PI/2)%n+n)%n-n/2;
                return .94*(.3*cos(n/2)/cos(a)+.7);
            case 3: return .98/sqrt(x*x+y*y/(.76*.76));
            case 4: return .93+.06*cos(12*t);
            case 5: return .89+.1*cos(8*t);
            case 6: return .84+.15*cos(6*t);
            default: return .9;
        }
    }
}
