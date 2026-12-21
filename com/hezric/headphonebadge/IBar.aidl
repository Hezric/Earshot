package com.hezric.headphonebadge;
interface IBar {
    boolean update(IBinder remote,String slot,int icon,String description) = 1;
    void destroy() = 16777114;
}
