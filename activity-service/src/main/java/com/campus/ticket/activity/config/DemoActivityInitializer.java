package com.campus.ticket.activity.config;

import com.campus.ticket.activity.entity.Activity;
import com.campus.ticket.activity.mapper.ActivityMapper;
import com.campus.ticket.activity.service.StockRedisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 演示活动数据。活动表为空时初始化 4 条数据，覆盖“正常报名 / 满员 / 热点 / 已结束”四种场景。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoActivityInitializer implements ApplicationRunner {

    private final ActivityMapper activityMapper;
    private final StockRedisService stockRedisService;

    @Value("${ticket.demo-data.enabled:true}")
    private boolean enabled;

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        Long count = activityMapper.selectCount(null);
        if (count != null && count > 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();

        Activity gala = build("2025 校园迎新晚会", "文艺", "大学生活动中心·礼堂",
                now.plusDays(3).withHour(19).withMinute(0).withSecond(0).withNano(0),
                now.plusDays(3).withHour(21).withMinute(30).withSecond(0).withNano(0),
                200, true, 60,
                "迎新晚会是每年新生入学后最重要的校园文化活动，包含歌舞、器乐、话剧、魔术等节目，"
                        + "现场凭电子票入场。请提前 30 分钟到场检票，逾期视为爽约。");

        Activity lecture = build("人工智能前沿讲座：大模型与具身智能", "讲座", "图书馆报告厅",
                now.plusDays(1).withHour(14).withMinute(0).withSecond(0).withNano(0),
                now.plusDays(1).withHour(16).withMinute(0).withSecond(0).withNano(0),
                50, false, 0,
                "邀请计算机学院教授介绍大模型技术演进与具身智能的最新进展，现场设提问环节。");

        Activity marathon = build("校园迷你马拉松（5km）", "体育", "东区田径场",
                now.plusDays(7).withHour(8).withMinute(0).withSecond(0).withNano(0),
                now.plusDays(7).withHour(11).withMinute(0).withSecond(0).withNano(0),
                100, true, 80,
                "5km 校园环跑，完赛发放纪念奖牌。报名需诚信分不低于 80，请量力而行。");

        Activity volunteer = build("图书馆图书整理志愿服务", "志愿", "图书馆三层",
                now.minusDays(2).withHour(9).withMinute(0).withSecond(0).withNano(0),
                now.minusDays(2).withHour(11).withMinute(30).withSecond(0).withNano(0),
                20, false, 0,
                "协助图书馆整理归还图书，可认定志愿时长 2.5 小时。");

        Activity[] all = {gala, lecture, marathon, volunteer};
        for (Activity activity : all) {
            activityMapper.insert(activity);
            stockRedisService.sync(activity.getId(), activity.getRemaining());
        }
        log.info("初始化 {} 条演示活动数据", all.length);
    }

    private Activity build(String title, String category, String location, LocalDateTime start,
                           LocalDateTime end, int capacity, boolean hot, int minCredit, String description) {
        Activity activity = new Activity();
        activity.setTitle(title);
        activity.setCategory(category);
        activity.setLocation(location);
        activity.setStartTime(start);
        activity.setEndTime(end);
        activity.setCapacity(capacity);
        activity.setRemaining(capacity);
        activity.setIsHot(hot ? 1 : 0);
        activity.setMinCredit(minCredit);
        activity.setDescription(description);
        activity.setOrganizerId(0L);
        activity.setOrganizerName("校学生会");
        activity.setStatus(Activity.STATUS_PUBLISHED);
        return activity;
    }
}
