package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.YouTubePublishingPort.Failure;
import liquibase.*;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="YOUTUBE_TEST_POSTGRES_URL", matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/postgres")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class YouTubeQuotaPostgresTest {
    private final String schema="youtube_quota_test_"+UUID.randomUUID().toString().replace("-","");
    private JdbcTemplate admin,jdbc;
    private DriverManagerDataSource data;
    private final Clock clock=Clock.fixed(Instant.parse("2026-12-03T05:00:00Z"),ZoneOffset.UTC);
    @BeforeAll void migrate() throws Exception {
        String url=System.getenv("YOUTUBE_TEST_POSTGRES_URL");
        admin=new JdbcTemplate(new DriverManagerDataSource(url,"kyc_e2e","")); admin.execute("CREATE SCHEMA "+schema);
        data=new DriverManagerDataSource(url+"?currentSchema="+schema,"kyc_e2e",""); jdbc=new JdbcTemplate(data);
        jdbc.execute("CREATE TABLE social_accounts(id uuid PRIMARY KEY)");
        try(var l=new Liquibase("db/changelog/changes/20261203010000-youtube-publishing.xml",new ClassLoaderResourceAccessor(),new JdbcConnection(data.getConnection()))) {
            l.update(new Contexts());
        }
    }
    @AfterAll void cleanup() { if(admin!=null)admin.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE"); }
    @BeforeEach void clear(){jdbc.execute("TRUNCATE youtube_quota_days,youtube_koc_upload_days");}
    private YouTubeQuotaBudget budget(int global,int individual,Clock time) {
        var target=new YouTubeQuotaBudget(jdbc,time,true,"project-fixture","",global,100,individual);
        var advice=new TransactionInterceptor(); advice.setTransactionManager(new DataSourceTransactionManager(data));
        advice.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);proxy.addAdvice(advice);
        return (YouTubeQuotaBudget)proxy.getProxy();
    }
    @Test void concurrentKocsCannotOverspendTheSharedProjectBudget() throws Exception {
        var b=budget(7,10,clock);var accepted=new AtomicInteger();var denied=new AtomicInteger();
        var pool=Executors.newFixedThreadPool(6);
        try {
            var tasks=new ArrayList<CompletableFuture<Void>>();
            for(int i=0;i<30;i++)tasks.add(CompletableFuture.runAsync(()->{
                try{b.takeUpload(UUID.randomUUID());accepted.incrementAndGet();}
                catch(Failure e){assertThat(e.code()).isEqualTo("QUOTA_UPLOAD");denied.incrementAndGet();}
            },pool));
            CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).get(30,TimeUnit.SECONDS);
            assertThat(accepted.get()).isEqualTo(7);assertThat(denied.get()).isEqualTo(23);
            assertThat(jdbc.queryForObject("SELECT used FROM youtube_quota_days WHERE bucket='UPLOAD'",Integer.class)).isEqualTo(7);
            assertThat(jdbc.queryForObject("SELECT sum(used) FROM youtube_koc_upload_days",Integer.class)).isEqualTo(7);
        }finally{pool.shutdownNow();}
    }
    @Test void individualLimitRollsBackItsSharedSlotAndDoesNotBlockOtherKocs() {
        var b=budget(100,2,clock);UUID first=UUID.randomUUID(),second=UUID.randomUUID();
        b.takeUpload(first);b.takeUpload(first);
        assertThatThrownBy(()->b.takeUpload(first)).isInstanceOf(Failure.class).hasMessage("QUOTA_ACCOUNT");
        b.takeUpload(second);
        assertThat(jdbc.queryForObject("SELECT used FROM youtube_quota_days WHERE bucket='UPLOAD'",Integer.class)).isEqualTo(3);
    }
    @Test void bucketsAndPacificCalendarDaysResetIndependently() {
        var b=budget(1,1,clock);UUID koc=UUID.randomUUID();b.takeUpload(koc);b.take("DATA");b.block("UPLOAD");
        b.take("DATA");
        assertThatThrownBy(()->b.takeUpload(koc)).isInstanceOf(Failure.class);
        var next=budget(1,1,Clock.fixed(Instant.parse("2026-12-03T08:00:01Z"),ZoneOffset.UTC));next.takeUpload(koc);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM youtube_quota_days WHERE bucket='UPLOAD'",Integer.class)).isEqualTo(2);
        assertThat(b.resetAt()).isEqualTo(Instant.parse("2026-12-03T08:00:00Z"));
        assertThat(budget(1,1,Clock.fixed(Instant.parse("2026-07-01T10:00:00Z"),ZoneOffset.UTC)).resetAt()).isEqualTo(Instant.parse("2026-07-02T07:00:00Z"));
    }
}
