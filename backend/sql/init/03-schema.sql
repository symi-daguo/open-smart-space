--
-- PostgreSQL database dump
--

\restrict ng3Uj3oMEWd7RR4KouaCuVV9pbcPKC8HZQ6TvkSqyThEoag1YK8HcaM1VUxuUc1

-- Dumped from database version 18.7 (Debian 18.7-1.pgdg12+2)
-- Dumped by pg_dump version 18.7 (Debian 18.7-1.pgdg12+2)

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: vector; Type: EXTENSION; Schema: -; Owner: -
--

CREATE EXTENSION IF NOT EXISTS vector WITH SCHEMA public;


--
-- Name: EXTENSION vector; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON EXTENSION vector IS 'vector data type and ivfflat and hnsw access methods';


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: agent_api_key; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.agent_api_key (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    robot_user_id bigint NOT NULL,
    key_prefix character varying(16) NOT NULL,
    key_hash character varying(128) NOT NULL,
    name character varying(64),
    expires_at timestamp without time zone,
    last_used_at timestamp without time zone,
    ip_whitelist character varying(255),
    rate_limit integer DEFAULT 600,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: agent_approval_task; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.agent_approval_task (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    source_type character varying(32) NOT NULL,
    source_id bigint,
    tool_name character varying(64),
    payload jsonb NOT NULL,
    summary character varying(512),
    status smallint DEFAULT 0,
    confirm_by bigint,
    confirm_time timestamp without time zone,
    execute_result jsonb,
    expire_time timestamp without time zone,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: agent_audit; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.agent_audit (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    api_key_id bigint,
    tool_name character varying(64),
    params_digest character varying(512),
    result_code integer,
    cost_ms integer,
    ip character varying(64),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    biz_id bigint
);


--
-- Name: COLUMN agent_audit.params_digest; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_audit.params_digest IS '入参规范化 JSON 的 SHA-256；key 校验类记录为 key:<sha256(前缀)>，不含明文';


--
-- Name: COLUMN agent_audit.biz_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_audit.biz_id IS '被操作的业务对象主键（设备 id / 场景 id / 凭证 id），只读查询为 NULL';


--
-- Name: agent_level; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.agent_level (
    id bigint NOT NULL,
    name character varying(64) NOT NULL,
    level integer NOT NULL,
    default_discount_percent integer DEFAULT 100 NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    remark text,
    tenant_id bigint DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE agent_level; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.agent_level IS '代理级别：1=一级代理 2=二级代理 3=门店 4=终端客户';


--
-- Name: COLUMN agent_level.level; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_level.level IS '层级数字，越小级别越高（进货价越低）';


--
-- Name: COLUMN agent_level.default_discount_percent; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_level.default_discount_percent IS '未配置 SKU 分级价时的默认折扣，100=按零售价，90=九折';


--
-- Name: agent_level_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.agent_level_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: agent_llm_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.agent_llm_config (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    enabled boolean DEFAULT false NOT NULL,
    base_url character varying(255),
    api_key character varying(512),
    model character varying(128),
    temperature numeric(3,2) DEFAULT 0.30 NOT NULL,
    max_tokens integer DEFAULT 1024 NOT NULL,
    system_prompt text,
    name character varying(64) NOT NULL,
    provider character varying(32) NOT NULL,
    deploy_type character varying(16) DEFAULT 'cloud'::character varying NOT NULL,
    is_default boolean DEFAULT false NOT NULL,
    allowed_tools text,
    remark character varying(255),
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64),
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: COLUMN agent_llm_config.base_url; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_llm_config.base_url IS 'OpenAI 兼容的 base url，如 https://api.deepseek.com/v1';


--
-- Name: COLUMN agent_llm_config.api_key; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_llm_config.api_key IS 'API Key；接口只返回尾号掩码';


--
-- Name: COLUMN agent_llm_config.model; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_llm_config.model IS '模型名，如 deepseek-chat';


--
-- Name: COLUMN agent_llm_config.system_prompt; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_llm_config.system_prompt IS '系统提示词；为空时用内置默认（业务看板助手）';


--
-- Name: COLUMN agent_llm_config.name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_llm_config.name IS '配置名称（同租户唯一，如 DeepSeek 主力 / 本地 Qwen）';


--
-- Name: COLUMN agent_llm_config.provider; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_llm_config.provider IS '厂商：deepseek/qwen/moonshot/zhipu/baichuan/openai/ollama/vllm/lmstudio/custom';


--
-- Name: COLUMN agent_llm_config.deploy_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_llm_config.deploy_type IS '部署方式：cloud 云端 / local 本地（内网自建）';


--
-- Name: COLUMN agent_llm_config.is_default; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_llm_config.is_default IS '是否本租户默认模型（同时只能有一个为 true，由服务层保证）';


--
-- Name: COLUMN agent_llm_config.allowed_tools; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.agent_llm_config.allowed_tools IS '允许操作的工具/板块，JSON 数组；空或 null 表示不限制';


--
-- Name: agent_policy; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.agent_policy (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    robot_user_id bigint NOT NULL,
    time_window character varying(64),
    max_batch_size integer DEFAULT 100,
    daily_quota integer DEFAULT 10000,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: agent_tool; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.agent_tool (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    robot_user_id bigint NOT NULL,
    tool_name character varying(64) NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    need_confirm boolean DEFAULT false NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: biz_acceptance; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.biz_acceptance (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    acceptance_no character varying(32) NOT NULL,
    project_id bigint NOT NULL,
    stage_name character varying(64) NOT NULL,
    stage_sort integer DEFAULT 0 NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    signer_name character varying(64),
    signer_phone character varying(32),
    sign_image character varying(512),
    photos jsonb DEFAULT '[]'::jsonb NOT NULL,
    rework_remark character varying(500),
    accept_time timestamp without time zone,
    operator_id bigint,
    confirm_user_id bigint,
    confirm_time timestamp without time zone,
    confirm_remark character varying(255),
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE biz_acceptance; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.biz_acceptance IS '项目验收单';


--
-- Name: COLUMN biz_acceptance.acceptance_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_acceptance.acceptance_no IS '验收单号：YS + yyyyMMdd + 4 位当日序号';


--
-- Name: COLUMN biz_acceptance.stage_name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_acceptance.stage_name IS '验收阶段，取自 prj_task.stage_name（按项目施工模板）';


--
-- Name: COLUMN biz_acceptance.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_acceptance.status IS '1 草稿 2 待确认 3 已通过 4 需整改 5 不通过 6 已作废';


--
-- Name: COLUMN biz_acceptance.signer_name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_acceptance.signer_name IS '客户签字人姓名';


--
-- Name: COLUMN biz_acceptance.sign_image; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_acceptance.sign_image IS '签字图片 URL';


--
-- Name: COLUMN biz_acceptance.photos; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_acceptance.photos IS '现场照片 URL 数组（jsonb）';


--
-- Name: COLUMN biz_acceptance.rework_remark; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_acceptance.rework_remark IS '整改项备注，结论为需整改/不通过时的整改清单';


--
-- Name: biz_dispatch_order; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.biz_dispatch_order (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dispatch_no character varying(32) NOT NULL,
    project_id bigint NOT NULL,
    stage_name character varying(64) NOT NULL,
    stage_sort integer DEFAULT 0 NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    worker_type smallint DEFAULT 1 NOT NULL,
    worker_user_id bigint,
    worker_dept_id bigint,
    worker_name character varying(64),
    worker_phone character varying(32),
    plan_start_date date,
    plan_end_date date,
    actual_start_date date,
    actual_end_date date,
    labor_fee numeric(12,2) DEFAULT 0 NOT NULL,
    assigner_id bigint,
    assign_time timestamp without time zone,
    finish_time timestamp without time zone,
    settle_time timestamp without time zone,
    cancel_reason character varying(255),
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    service_province character varying(32),
    service_city character varying(32),
    service_county character varying(32),
    service_address character varying(500),
    buyer_name character varying(64),
    buyer_phone character varying(32),
    third_serve_category integer,
    third_serve_type integer,
    third_error_msg character varying(512),
    source smallint DEFAULT 1,
    third_order_no character varying(64),
    third_status character varying(32),
    third_master_name character varying(64),
    third_master_phone character varying(32),
    third_fee numeric(14,2),
    third_sync_time timestamp without time zone
);


--
-- Name: TABLE biz_dispatch_order; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.biz_dispatch_order IS '项目派工单';


--
-- Name: COLUMN biz_dispatch_order.dispatch_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.dispatch_no IS '派工单号：PG + yyyyMMdd + 4 位当日序号';


--
-- Name: COLUMN biz_dispatch_order.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.status IS '1 待派单 2 已派单 3 施工中 4 已完工 5 已结算 6 已作废';


--
-- Name: COLUMN biz_dispatch_order.worker_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.worker_type IS '1 内部员工（有 worker_user_id）2 外部师傅（只有姓名+电话）';


--
-- Name: COLUMN biz_dispatch_order.labor_fee; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.labor_fee IS '工费金额，已结算后不可修改';


--
-- Name: COLUMN biz_dispatch_order.service_province; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.service_province IS '上门服务地址-省';


--
-- Name: COLUMN biz_dispatch_order.service_city; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.service_city IS '上门服务地址-市';


--
-- Name: COLUMN biz_dispatch_order.service_county; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.service_county IS '上门服务地址-区/县';


--
-- Name: COLUMN biz_dispatch_order.service_address; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.service_address IS '上门服务地址-详细（除省市区外）';


--
-- Name: COLUMN biz_dispatch_order.buyer_name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.buyer_name IS '客户姓名（第三方下单必填）';


--
-- Name: COLUMN biz_dispatch_order.buyer_phone; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.buyer_phone IS '客户手机号（第三方下单必填）';


--
-- Name: COLUMN biz_dispatch_order.third_serve_category; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.third_serve_category IS '第三方服务类目';


--
-- Name: COLUMN biz_dispatch_order.third_serve_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.third_serve_type IS '第三方服务类型';


--
-- Name: COLUMN biz_dispatch_order.third_error_msg; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.third_error_msg IS '派单到第三方失败的原因';


--
-- Name: COLUMN biz_dispatch_order.source; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.source IS '来源：1=自有工人 2=万师傅 3=鲁班到家';


--
-- Name: COLUMN biz_dispatch_order.third_order_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.third_order_no IS '第三方平台订单号';


--
-- Name: COLUMN biz_dispatch_order.third_status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.third_status IS '第三方原始状态字符串（不直接映射，保留原值便于排查）';


--
-- Name: COLUMN biz_dispatch_order.third_master_name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.third_master_name IS '平台指派的师傅姓名';


--
-- Name: COLUMN biz_dispatch_order.third_master_phone; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.third_master_phone IS '平台师傅联系电话（多为隐私号，有有效期）';


--
-- Name: COLUMN biz_dispatch_order.third_fee; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.third_fee IS '平台费用（报价/结算金额）';


--
-- Name: COLUMN biz_dispatch_order.third_sync_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_dispatch_order.third_sync_time IS '最后与平台同步时间';


--
-- Name: biz_inspection; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.biz_inspection (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    inspection_no character varying(32) NOT NULL,
    project_id bigint NOT NULL,
    type smallint DEFAULT 1 NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    items jsonb DEFAULT '[]'::jsonb NOT NULL,
    inspector_id bigint,
    inspector_name character varying(64),
    inspect_time timestamp without time zone,
    conclusion character varying(255),
    issue_count integer DEFAULT 0 NOT NULL,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE biz_inspection; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.biz_inspection IS '项目巡检单';


--
-- Name: COLUMN biz_inspection.inspection_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_inspection.inspection_no IS '巡检单号：XJ + yyyyMMdd + 4 位当日序号';


--
-- Name: COLUMN biz_inspection.type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_inspection.type IS '1 定期巡检 2 专项巡检 3 整改复检';


--
-- Name: COLUMN biz_inspection.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_inspection.status IS '1 待巡检 2 已巡检 3 有整改项 4 整改完成 5 已作废';


--
-- Name: COLUMN biz_inspection.items; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_inspection.items IS '巡检项数组（jsonb）：项名 / 是否合格 / 备注 / 照片';


--
-- Name: COLUMN biz_inspection.issue_count; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_inspection.issue_count IS '不合格项数量 = 本次生成的整改项条数';


--
-- Name: biz_inspection_issue; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.biz_inspection_issue (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    inspection_id bigint NOT NULL,
    project_id bigint NOT NULL,
    description character varying(500) NOT NULL,
    due_date date,
    status smallint DEFAULT 1 NOT NULL,
    recheck_no character varying(32),
    recheck_time timestamp without time zone,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE biz_inspection_issue; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.biz_inspection_issue IS '巡检整改项（巡检项不合格时自动生成）';


--
-- Name: COLUMN biz_inspection_issue.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_inspection_issue.status IS '1 待整改 2 已整改 3 已复检';


--
-- Name: COLUMN biz_inspection_issue.recheck_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_inspection_issue.recheck_no IS '复检单号，由整改复检单回填';


--
-- Name: biz_verify_batch; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.biz_verify_batch (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    name character varying(128) NOT NULL,
    biz_type smallint DEFAULT 9 NOT NULL,
    biz_ref character varying(64) DEFAULT NULL::character varying,
    total integer DEFAULT 0 NOT NULL,
    remark character varying(255) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: biz_verify_code; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.biz_verify_code (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    batch_id bigint NOT NULL,
    code character varying(16) NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    used_time timestamp without time zone,
    used_by character varying(64) DEFAULT NULL::character varying,
    used_remark character varying(255) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: COLUMN biz_verify_code.code; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_verify_code.code IS '8 位大写字母+数字，去掉 0/O/I/1 易混淆字符';


--
-- Name: COLUMN biz_verify_code.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_verify_code.status IS '0 未使用 1 已核销 2 已作废；核销靠 status=0 的条件更新保证原子';


--
-- Name: biz_wanshifu_callback_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.biz_wanshifu_callback_log (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    callback_type character varying(32) NOT NULL,
    third_order_no character varying(64),
    raw_body text,
    sign_valid boolean,
    process_result character varying(32),
    error_msg character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE biz_wanshifu_callback_log; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.biz_wanshifu_callback_log IS '万师傅回调日志（原文留档，便于联调排查）';


--
-- Name: COLUMN biz_wanshifu_callback_log.callback_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_wanshifu_callback_log.callback_type IS 'order=下单结果 node=服务节点';


--
-- Name: COLUMN biz_wanshifu_callback_log.raw_body; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_wanshifu_callback_log.raw_body IS '回调原文，原样保存';


--
-- Name: COLUMN biz_wanshifu_callback_log.sign_valid; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_wanshifu_callback_log.sign_valid IS '验签结果；null 表示未开启验签';


--
-- Name: COLUMN biz_wanshifu_callback_log.process_result; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.biz_wanshifu_callback_log.process_result IS 'success=已处理 skipped=跳过 failed=失败';


--
-- Name: biz_wanshifu_callback_log_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.biz_wanshifu_callback_log_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: brand_asset; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.brand_asset (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    asset_type character varying(32) NOT NULL,
    file_url character varying(512) NOT NULL,
    file_hash character varying(64),
    width integer,
    height integer,
    version integer DEFAULT 1,
    is_current boolean DEFAULT true NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: brand_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.brand_config (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    brand_name character varying(64) DEFAULT '智能空间平台'::character varying NOT NULL,
    brand_short character varying(32) DEFAULT '智能先宗'::character varying,
    slogan character varying(128),
    company_name character varying(128),
    logo_light character varying(512),
    logo_dark character varying(512),
    logo_mark character varying(512),
    favicon character varying(512),
    login_bg character varying(512),
    color_config jsonb NOT NULL,
    theme_code character varying(32) DEFAULT 'default'::character varying,
    copyright character varying(128),
    icp_no character varying(64),
    contact_phone character varying(32),
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: brand_kb_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.brand_kb_config (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    brand_id bigint,
    name character varying(64) NOT NULL,
    base_url character varying(255) NOT NULL,
    api_key character varying(512) NOT NULL,
    weknora_tenant_id character varying(64),
    knowledge_base_ids text,
    enabled boolean DEFAULT true NOT NULL,
    remark character varying(255),
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    updater character varying(64),
    provider character varying(32) DEFAULT 'weknora'::character varying NOT NULL
);


--
-- Name: TABLE brand_kb_config; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.brand_kb_config IS '品牌知识库配置：只存连接信息，知识库引擎由品牌方自行部署';


--
-- Name: COLUMN brand_kb_config.brand_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.brand_kb_config.brand_id IS '关联 brand；NULL 表示全品牌公共知识库';


--
-- Name: COLUMN brand_kb_config.api_key; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.brand_kb_config.api_key IS 'WeKnora API Key，加密存储，接口返回掩码';


--
-- Name: COLUMN brand_kb_config.weknora_tenant_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.brand_kb_config.weknora_tenant_id IS 'WeKnora 空间 ID，多品牌共用一套服务时用于隔离';


--
-- Name: COLUMN brand_kb_config.knowledge_base_ids; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.brand_kb_config.knowledge_base_ids IS '限定可检索的知识库 ID，JSON 数组；空表示该空间下全部';


--
-- Name: COLUMN brand_kb_config.provider; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.brand_kb_config.provider IS '引擎类型：weknora 外部引擎转发 / builtin 内置 pgvector 检索（缺省 weknora，历史数据语义不变）';


--
-- Name: brand_theme; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.brand_theme (
    id bigint NOT NULL,
    theme_code character varying(32) NOT NULL,
    theme_name character varying(64) NOT NULL,
    industry character varying(32),
    color_config jsonb NOT NULL,
    layout_config jsonb,
    preview_img character varying(512),
    built_in smallint DEFAULT 1,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: crm_aftersale; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_aftersale (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    ticket_no character varying(32) NOT NULL,
    customer_id bigint NOT NULL,
    project_id bigint,
    contact_name character varying(32),
    contact_phone character varying(20),
    address character varying(255),
    type_id bigint,
    problem_desc text,
    images jsonb DEFAULT '[]'::jsonb,
    status smallint DEFAULT 1 NOT NULL,
    urgency smallint DEFAULT 1 NOT NULL,
    assign_user_id bigint,
    assign_time timestamp without time zone,
    accept_time timestamp without time zone,
    arrive_time timestamp without time zone,
    finish_time timestamp without time zone,
    close_time timestamp without time zone,
    solution_id bigint,
    solution_desc text,
    cost_amount numeric(12,2) DEFAULT 0,
    fee_amount numeric(12,2) DEFAULT 0,
    is_free boolean DEFAULT false,
    source smallint DEFAULT 1,
    remark text,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    dept_id bigint
);


--
-- Name: TABLE crm_aftersale; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.crm_aftersale IS '售后工单';


--
-- Name: COLUMN crm_aftersale.ticket_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale.ticket_no IS '工单号 AS + yyyyMMdd + 4 位当日序号';


--
-- Name: COLUMN crm_aftersale.images; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale.images IS '报修图片 URL 数组';


--
-- Name: COLUMN crm_aftersale.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale.status IS '0 已取消 1 待派单 2 待接收 3 服务中 4 已完成 5 已关单';


--
-- Name: COLUMN crm_aftersale.urgency; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale.urgency IS '1 普通 2 紧急';


--
-- Name: COLUMN crm_aftersale.cost_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale.cost_amount IS '本次售后成本（材料 + 人工），用于算售后毛利';


--
-- Name: COLUMN crm_aftersale.fee_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale.fee_amount IS '向客户收取的费用，保修期内为 0';


--
-- Name: COLUMN crm_aftersale.is_free; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale.is_free IS '是否免费（保修）：完成时按 fee_amount = 0 判定';


--
-- Name: COLUMN crm_aftersale.source; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale.source IS '1 客户报修 2 内部创建 3 项目转售后';


--
-- Name: COLUMN crm_aftersale.dept_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale.dept_id IS '归属部门：创建时取客户部门，数据权限锚点';


--
-- Name: crm_aftersale_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_aftersale_log (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    ticket_id bigint NOT NULL,
    action character varying(32) NOT NULL,
    from_status smallint,
    to_status smallint,
    operator_id bigint,
    remark character varying(255),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: TABLE crm_aftersale_log; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.crm_aftersale_log IS '售后工单流转日志，只增不删';


--
-- Name: COLUMN crm_aftersale_log.action; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale_log.action IS 'create/assign/accept/arrive/finish/close/reject/cancel';


--
-- Name: crm_aftersale_solution; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_aftersale_solution (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(32) NOT NULL,
    sort integer DEFAULT 0,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE crm_aftersale_solution; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.crm_aftersale_solution IS '售后解决方式';


--
-- Name: COLUMN crm_aftersale_solution.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale_solution.status IS '0 启用 1 停用';


--
-- Name: crm_aftersale_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_aftersale_type (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(32) NOT NULL,
    sort integer DEFAULT 0,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE crm_aftersale_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.crm_aftersale_type IS '售后类型';


--
-- Name: COLUMN crm_aftersale_type.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_aftersale_type.status IS '0 启用 1 停用';


--
-- Name: crm_agent_chat_message; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_agent_chat_message (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    session_id bigint NOT NULL,
    user_id bigint NOT NULL,
    source smallint DEFAULT 1 NOT NULL,
    role smallint NOT NULL,
    content text DEFAULT ''::text NOT NULL,
    tool_steps jsonb,
    refs jsonb,
    cost_ms integer,
    deleted smallint DEFAULT 0 NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL
);


--
-- Name: crm_agent_chat_session; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_agent_chat_session (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    user_id bigint NOT NULL,
    source smallint DEFAULT 1 NOT NULL,
    title character varying(128) DEFAULT ''::character varying NOT NULL,
    last_time timestamp without time zone DEFAULT now() NOT NULL,
    msg_count integer DEFAULT 0 NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL
);


--
-- Name: crm_appointment; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_appointment (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint NOT NULL,
    customer_id bigint,
    customer_name character varying(64) NOT NULL,
    phone character varying(32),
    appoint_time timestamp without time zone NOT NULL,
    store_id bigint,
    status smallint DEFAULT 1 NOT NULL,
    remark character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: crm_channel; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_channel (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    code character varying(64),
    sort integer DEFAULT 0 NOT NULL,
    enabled smallint DEFAULT 1 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: crm_customer; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_customer (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint NOT NULL,
    owner_id bigint,
    customer_no character varying(32),
    name character varying(64) NOT NULL,
    company_name character varying(128),
    project_name character varying(128),
    phone character varying(32),
    region_code character varying(32),
    address character varying(255),
    status smallint DEFAULT 1,
    level smallint,
    area_size numeric(8,2),
    house_type character varying(32),
    channel_id bigint,
    source_id bigint,
    price_level_id bigint,
    stage character varying(32),
    demand text,
    remark text,
    next_follow_time timestamp without time zone,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    pool_status smallint DEFAULT 1 NOT NULL,
    assign_time timestamp without time zone,
    last_follow_time timestamp without time zone,
    reclaim_count integer DEFAULT 0 NOT NULL,
    release_time timestamp without time zone
);


--
-- Name: COLUMN crm_customer.pool_status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_customer.pool_status IS '客户池状态：1 私海 2 公海';


--
-- Name: COLUMN crm_customer.assign_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_customer.assign_time IS '最近一次分配时间';


--
-- Name: COLUMN crm_customer.last_follow_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_customer.last_follow_time IS '最近跟进时间（回收判定用）';


--
-- Name: COLUMN crm_customer.reclaim_count; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_customer.reclaim_count IS '被回收（退回公海）的次数';


--
-- Name: COLUMN crm_customer.release_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_customer.release_time IS '最近一次退回公海的时间；为空表示从未退回过';


--
-- Name: crm_customer_field_value; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_customer_field_value (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    customer_id bigint NOT NULL,
    field_key character varying(64) NOT NULL,
    field_value text,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: COLUMN crm_customer_field_value.field_value; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.crm_customer_field_value.field_value IS '字段值：text 原文 / number 普通十进制字符串 / date yyyy-MM-dd / select 选项文本 / multiselect JSON 数组字符串';


--
-- Name: crm_field_def; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_field_def (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    field_key character varying(64) NOT NULL,
    field_name character varying(64) NOT NULL,
    field_type character varying(32) NOT NULL,
    options jsonb,
    required boolean DEFAULT false NOT NULL,
    visible_web boolean DEFAULT true NOT NULL,
    visible_mp boolean DEFAULT true NOT NULL,
    sort integer DEFAULT 0,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: crm_search_field; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_search_field (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    field_key character varying(64) NOT NULL,
    field_label character varying(64) NOT NULL,
    field_type smallint DEFAULT 1 NOT NULL,
    options jsonb DEFAULT '[]'::jsonb NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    enabled smallint DEFAULT 1 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: crm_setting_dict; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.crm_setting_dict (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dict_key character varying(64) NOT NULL,
    dict_label character varying(64) NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    enabled smallint DEFAULT 1 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: doc_page_image; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.doc_page_image (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    page_type character varying(32) NOT NULL,
    image_url character varying(512) NOT NULL,
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64),
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: edu_attendance; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_attendance (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    schedule_id bigint NOT NULL,
    student_id bigint NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    check_time timestamp without time zone,
    remark character varying(512) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: edu_class; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_class (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    code character varying(64) DEFAULT NULL::character varying,
    name character varying(128) NOT NULL,
    course_id bigint,
    teacher_id bigint,
    start_date date,
    end_date date,
    classroom character varying(128) DEFAULT NULL::character varying,
    capacity integer DEFAULT 0 NOT NULL,
    enrolled integer DEFAULT 0 NOT NULL,
    fee numeric(12,2) DEFAULT 0 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    remark character varying(512) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: edu_course; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_course (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    code character varying(64) DEFAULT NULL::character varying,
    name character varying(128) NOT NULL,
    cover character varying(512) DEFAULT NULL::character varying,
    category character varying(64) DEFAULT NULL::character varying,
    level smallint DEFAULT 1 NOT NULL,
    summary character varying(512) DEFAULT NULL::character varying,
    outline text,
    duration_hours numeric(8,1) DEFAULT 0 NOT NULL,
    price numeric(12,2) DEFAULT 0 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: edu_enrollment; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_enrollment (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    student_id bigint NOT NULL,
    class_id bigint NOT NULL,
    enroll_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    fee numeric(12,2) DEFAULT 0 NOT NULL,
    paid_amount numeric(12,2) DEFAULT 0 NOT NULL,
    pay_status smallint DEFAULT 0 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    remark character varying(512) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: edu_schedule; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_schedule (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    class_id bigint NOT NULL,
    lesson_date date NOT NULL,
    start_time character varying(8) NOT NULL,
    end_time character varying(8) NOT NULL,
    teacher_id bigint,
    classroom character varying(128) DEFAULT NULL::character varying,
    topic character varying(255) DEFAULT NULL::character varying,
    status smallint DEFAULT 0 NOT NULL,
    remark character varying(512) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: edu_score_record; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_score_record (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    event_id bigint NOT NULL,
    session_id bigint NOT NULL,
    openid character varying(64) NOT NULL,
    nickname character varying(64) DEFAULT NULL::character varying,
    avatar character varying(512) DEFAULT NULL::character varying,
    d1_major smallint NOT NULL,
    d2_practical smallint NOT NULL,
    d3_expression smallint NOT NULL,
    d4_courseware smallint NOT NULL,
    d5_inspiring smallint NOT NULL,
    total smallint NOT NULL,
    invalid smallint DEFAULT 0 NOT NULL,
    invalid_reason character varying(255) DEFAULT NULL::character varying,
    client_ip character varying(64) DEFAULT NULL::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: COLUMN edu_score_record.openid; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.edu_score_record.openid IS '扫码用户 openid（社交账号标识）；到场判定依据：本场有记录即视为到场';


--
-- Name: edu_scoring_draw; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_scoring_draw (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    event_id bigint NOT NULL,
    session_id bigint NOT NULL,
    winner_openid character varying(64) DEFAULT NULL::character varying,
    winner_nickname character varying(64) DEFAULT NULL::character varying,
    prize_name character varying(128) DEFAULT NULL::character varying,
    status smallint DEFAULT 0 NOT NULL,
    draw_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    confirm_time timestamp without time zone,
    remark character varying(255) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: edu_scoring_event; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_scoring_event (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    name character varying(128) NOT NULL,
    description character varying(512) DEFAULT NULL::character varying,
    status smallint DEFAULT 0 NOT NULL,
    score_seconds integer DEFAULT 120 NOT NULL,
    base_n integer,
    settle_time timestamp without time zone,
    remark character varying(255) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: edu_scoring_result; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_scoring_result (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    event_id bigint NOT NULL,
    teacher_id bigint,
    teacher_name character varying(64) DEFAULT NULL::character varying,
    valid_votes integer DEFAULT 0 NOT NULL,
    base_n integer,
    dropped_votes integer DEFAULT 0 NOT NULL,
    final_score integer DEFAULT 0 NOT NULL,
    rank_no integer,
    settle_time timestamp without time zone,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    d1_total integer,
    d2_total integer,
    d3_total integer,
    d4_total integer,
    d5_total integer
);


--
-- Name: COLUMN edu_scoring_result.base_n; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.edu_scoring_result.base_n IS '全场统一计票基准 N = 有票导师里的最低有效票数（0 票导师不进榜）';


--
-- Name: COLUMN edu_scoring_result.final_score; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.edu_scoring_result.final_score IS '保留 N 张有效票的 5 维度总分之和，最大 N*50';


--
-- Name: COLUMN edu_scoring_result.d1_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.edu_scoring_result.d1_total IS '课程专业度总分（保留的 N 张票求和，非平均）';


--
-- Name: COLUMN edu_scoring_result.d2_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.edu_scoring_result.d2_total IS '内容实用性总分';


--
-- Name: COLUMN edu_scoring_result.d3_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.edu_scoring_result.d3_total IS '现场表达力总分';


--
-- Name: COLUMN edu_scoring_result.d4_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.edu_scoring_result.d4_total IS '课件精致度总分';


--
-- Name: COLUMN edu_scoring_result.d5_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.edu_scoring_result.d5_total IS '价值启发性总分';


--
-- Name: edu_scoring_session; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_scoring_session (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    event_id bigint NOT NULL,
    schedule_id bigint,
    teacher_id bigint,
    teacher_name character varying(64) DEFAULT NULL::character varying,
    session_no integer DEFAULT 1 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    score_open_time timestamp without time zone,
    score_close_time timestamp without time zone,
    remark character varying(255) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    scoring_seconds integer
);


--
-- Name: edu_student; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_student (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    code character varying(64) DEFAULT NULL::character varying,
    name character varying(64) NOT NULL,
    phone character varying(32) DEFAULT NULL::character varying,
    gender smallint DEFAULT 0 NOT NULL,
    birthday date,
    avatar character varying(512) DEFAULT NULL::character varying,
    source character varying(64) DEFAULT NULL::character varying,
    company character varying(128) DEFAULT NULL::character varying,
    "position" character varying(64) DEFAULT NULL::character varying,
    level smallint DEFAULT 1 NOT NULL,
    total_hours numeric(10,1) DEFAULT 0 NOT NULL,
    consumed_hours numeric(10,1) DEFAULT 0 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    remark character varying(512) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: edu_teacher; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.edu_teacher (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    name character varying(64) NOT NULL,
    avatar character varying(512) DEFAULT NULL::character varying,
    phone character varying(32) DEFAULT NULL::character varying,
    title character varying(64) DEFAULT NULL::character varying,
    expertise character varying(255) DEFAULT NULL::character varying,
    intro text,
    hourly_rate numeric(10,2) DEFAULT 0 NOT NULL,
    total_hours numeric(10,1) DEFAULT 0 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: ele_contract; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ele_contract (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    contract_no character varying(64) NOT NULL,
    template_id bigint CONSTRAINT ele_contract_template_id_not_null1 NOT NULL,
    title character varying(200) NOT NULL,
    customer_id bigint,
    project_id bigint,
    plan_id bigint,
    field_values jsonb DEFAULT '{}'::jsonb NOT NULL,
    pdf_url character varying(512),
    signed_pdf_url character varying(512),
    status smallint DEFAULT 1 NOT NULL,
    seal_id bigint,
    sign_user_id bigint,
    sign_time timestamp without time zone,
    content_hash character varying(64),
    prev_hash character varying(64),
    sign_log jsonb DEFAULT '[]'::jsonb NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    dept_id bigint DEFAULT 0 NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    contract_amount numeric(14,2)
);


--
-- Name: TABLE ele_contract; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.ele_contract IS '电子合同';


--
-- Name: COLUMN ele_contract.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_contract.status IS '1 草稿 2 待签署 3 已签署 4 已作废';


--
-- Name: COLUMN ele_contract.content_hash; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_contract.content_hash IS '签署后 PDF 的 SHA-256 十六进制';


--
-- Name: COLUMN ele_contract.prev_hash; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_contract.prev_hash IS '上一版 PDF 的 SHA-256，形成哈希链';


--
-- Name: COLUMN ele_contract.sign_log; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_contract.sign_log IS '签署证据链（jsonb 数组）';


--
-- Name: COLUMN ele_contract.contract_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_contract.contract_amount IS '合同金额快照（建合同时取 plan_main.final_amount）；签署后不再变更，用于合同对账';


--
-- Name: ele_contract_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ele_contract_template (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(128) NOT NULL,
    template_no character varying(64) NOT NULL,
    pdf_url character varying(512) NOT NULL,
    page_count integer DEFAULT 1 NOT NULL,
    fields jsonb DEFAULT '[]'::jsonb NOT NULL,
    base_images jsonb DEFAULT '{}'::jsonb NOT NULL,
    description character varying(500),
    enabled smallint DEFAULT 1 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE ele_contract_template; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.ele_contract_template IS '合同模板';


--
-- Name: COLUMN ele_contract_template.fields; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_contract_template.fields IS '字段定义数组（jsonb）';


--
-- Name: COLUMN ele_contract_template.base_images; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_contract_template.base_images IS '每页标注底图（jsonb 对象）';


--
-- Name: ele_seal; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ele_seal (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    seal_type smallint DEFAULT 1 NOT NULL,
    image_url character varying(512) NOT NULL,
    image_width integer,
    image_height integer,
    opacity smallint DEFAULT 100 NOT NULL,
    default_flag smallint DEFAULT 0 NOT NULL,
    enabled smallint DEFAULT 1 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE ele_seal; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.ele_seal IS '电子印章';


--
-- Name: COLUMN ele_seal.seal_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_seal.seal_type IS '印章类型：1 企业公章 2 合同章 3 个人签名章';


--
-- Name: COLUMN ele_seal.opacity; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_seal.opacity IS '盖章不透明度，0~100 百分比';


--
-- Name: COLUMN ele_seal.default_flag; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.ele_seal.default_flag IS '是否默认章：1 是（同租户唯一）';


--
-- Name: fin_balance; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fin_balance (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint NOT NULL,
    period character varying(7) NOT NULL,
    income_total numeric(14,2) DEFAULT 0,
    expense_total numeric(14,2) DEFAULT 0,
    balance_amount numeric(14,2) DEFAULT 0,
    voucher_count integer DEFAULT 0,
    status smallint DEFAULT 0,
    archived_time timestamp without time zone,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE fin_balance; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.fin_balance IS '结存归档（部门 + 账期唯一，可重新归档覆盖）';


--
-- Name: COLUMN fin_balance.period; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_balance.period IS '账期 YYYY-MM';


--
-- Name: COLUMN fin_balance.balance_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_balance.balance_amount IS '归档时点的结存快照 = 归档时收入合计 - 支出合计';


--
-- Name: COLUMN fin_balance.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_balance.status IS '0 已撤销（曾有归档，已取消）1 已归档（冻结中）';


--
-- Name: COLUMN fin_balance.archived_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_balance.archived_time IS '归档时点；被取消归档后语义变为「原快照时点」，不因撤销而清空';


--
-- Name: fin_flow; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fin_flow (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    voucher_id bigint NOT NULL,
    dept_id bigint NOT NULL,
    direction smallint NOT NULL,
    amount numeric(14,2) NOT NULL,
    balance_after numeric(14,2),
    biz_no character varying(32),
    remark character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_fin_flow_amount CHECK ((amount > (0)::numeric))
);


--
-- Name: TABLE fin_flow; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.fin_flow IS '资金流水（只增不改不删，差错靠冲正）';


--
-- Name: COLUMN fin_flow.voucher_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_flow.voucher_id IS '来源凭证';


--
-- Name: COLUMN fin_flow.direction; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_flow.direction IS '1 入账 2 出账（冲正流水方向取反）';


--
-- Name: COLUMN fin_flow.amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_flow.amount IS '永远存正数，方向由 direction 表达';


--
-- Name: COLUMN fin_flow.balance_after; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_flow.balance_after IS '本笔之后的部门余额 = 上一笔 balance_after ± amount';


--
-- Name: fin_settlement_method; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fin_settlement_method (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    code character varying(32) NOT NULL,
    name character varying(32) NOT NULL,
    is_default boolean DEFAULT false NOT NULL,
    sort integer DEFAULT 0,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE fin_settlement_method; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.fin_settlement_method IS '结算方式字典（现金/扫码支付/银行卡转账/POS 刷卡…）';


--
-- Name: COLUMN fin_settlement_method.code; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_settlement_method.code IS '结算方式编码（数字字符串），即写入 fin_voucher.pay_method 的值';


--
-- Name: COLUMN fin_settlement_method.is_default; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_settlement_method.is_default IS '是否默认：同一租户最多一个';


--
-- Name: COLUMN fin_settlement_method.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_settlement_method.status IS '0 启用 1 停用';


--
-- Name: fin_subject; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fin_subject (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    code character varying(32) NOT NULL,
    name character varying(32) NOT NULL,
    direction smallint DEFAULT 1 NOT NULL,
    parent_id bigint,
    sort integer DEFAULT 0,
    status smallint DEFAULT 0,
    built_in boolean DEFAULT false NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE fin_subject; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.fin_subject IS '收支科目字典（两级，内置项不可删）';


--
-- Name: COLUMN fin_subject.code; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_subject.code IS '科目编码，即写入 fin_voucher.income_type/expense_type 的值，用过不建议改';


--
-- Name: COLUMN fin_subject.direction; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_subject.direction IS '1 收入 2 支出';


--
-- Name: COLUMN fin_subject.parent_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_subject.parent_id IS '父级科目；为空表示一级科目（收入/支出）';


--
-- Name: COLUMN fin_subject.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_subject.status IS '0 启用 1 停用';


--
-- Name: COLUMN fin_subject.built_in; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_subject.built_in IS '系统内置：不可删除，只可停用';


--
-- Name: fin_voucher; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fin_voucher (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint NOT NULL,
    voucher_no character varying(32),
    biz_type smallint NOT NULL,
    amount numeric(14,2) NOT NULL,
    income_type character varying(32) DEFAULT ''::character varying,
    expense_type character varying(32) DEFAULT ''::character varying,
    project_id bigint,
    customer_id bigint,
    pay_method smallint,
    pay_time timestamp without time zone,
    account character varying(64),
    remark character varying(512),
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    contract_id bigint,
    CONSTRAINT ck_fin_voucher_amount CHECK ((amount > (0)::numeric))
);


--
-- Name: TABLE fin_voucher; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.fin_voucher IS '收支凭证（可编辑可删除，删除时流水改为冲正）';


--
-- Name: COLUMN fin_voucher.biz_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_voucher.biz_type IS '1 收入 2 支出';


--
-- Name: COLUMN fin_voucher.amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_voucher.amount IS '金额，> 0，最多两位小数';


--
-- Name: COLUMN fin_voucher.income_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_voucher.income_type IS '收入类别：回款/预收/其他';


--
-- Name: COLUMN fin_voucher.expense_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_voucher.expense_type IS '支出类别：采购/人工/材料/差旅/其他';


--
-- Name: COLUMN fin_voucher.project_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_voucher.project_id IS '关联项目（可空，不做跨模块外键校验）';


--
-- Name: COLUMN fin_voucher.pay_method; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_voucher.pay_method IS '1 现金 2 银行 3 扫码支付 4 第三方支付 5 承兑';


--
-- Name: COLUMN fin_voucher.pay_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_voucher.pay_time IS '收付款时间，账期按它归集';


--
-- Name: COLUMN fin_voucher.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_voucher.status IS '0 已记账 1 已冲正';


--
-- Name: COLUMN fin_voucher.contract_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.fin_voucher.contract_id IS '关联电子合同 ele_contract.id（可空）；合同对账按它归集收款';


--
-- Name: fms_account_set; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_account_set (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    company_code text,
    company_name text,
    company_profile text,
    industry text,
    location text,
    legal_representative text,
    legal_representative_id_number text,
    business_license_number text,
    organization_code text,
    remark text,
    contact_name text,
    office_telephone text,
    mobile text,
    fax_number text,
    qq_number text,
    email text,
    other_contact text,
    address text,
    currency_id bigint DEFAULT 0,
    start_time timestamp without time zone,
    standard integer DEFAULT 0,
    initialized boolean,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_account_user; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_account_user (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    account_set_id bigint DEFAULT 0,
    user_id bigint DEFAULT 0,
    default_status boolean,
    founder boolean,
    level integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_assist_combination; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_assist_combination (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    subject_id bigint DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    items text,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_auxiliary_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_auxiliary_item (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    code text,
    name text,
    auxiliary_type_id bigint DEFAULT 0,
    status integer DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    remark text,
    specification text,
    unit text,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_auxiliary_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_auxiliary_type (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    system_preset boolean,
    account_set_id bigint DEFAULT 0,
    type integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_balance_sheet_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_balance_sheet_config (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    row_no integer DEFAULT 0,
    formula text,
    remark text,
    editable boolean,
    sort integer DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    level integer DEFAULT 0,
    row_id integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_balance_sheet_report; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_balance_sheet_report (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    from_period integer DEFAULT 0,
    to_period integer DEFAULT 0,
    type integer DEFAULT 0,
    level integer DEFAULT 0,
    name text,
    row_no integer DEFAULT 0,
    formula text,
    remark text,
    editable boolean,
    sort integer DEFAULT 0,
    opening_amount numeric(14,2) DEFAULT 0,
    closing_amount numeric(14,2) DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    settled boolean,
    row_id integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_cash_flow_extend_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_cash_flow_extend_config (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    row_no integer DEFAULT 0,
    formula text,
    remark text,
    category integer DEFAULT 0,
    type integer DEFAULT 0,
    current_amount numeric(14,2) DEFAULT 0,
    year_amount numeric(14,2) DEFAULT 0,
    editable boolean,
    account_set_id bigint DEFAULT 0,
    sort integer DEFAULT 0,
    level integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_cash_flow_extend_data; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_cash_flow_extend_data (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    row_no integer DEFAULT 0,
    formula text,
    remark text,
    category integer DEFAULT 0,
    current_amount numeric(14,2) DEFAULT 0,
    year_amount numeric(14,2) DEFAULT 0,
    from_period integer DEFAULT 0,
    editable boolean,
    account_set_id bigint DEFAULT 0,
    sort integer DEFAULT 0,
    to_period integer DEFAULT 0,
    type integer DEFAULT 0,
    level integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_cash_flow_statement_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_cash_flow_statement_config (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    row_no integer DEFAULT 0,
    formula text,
    remark text,
    editable boolean,
    sort integer DEFAULT 0,
    category integer DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    level integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_cash_flow_statement_report; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_cash_flow_statement_report (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    from_period integer DEFAULT 0,
    name text,
    row_no integer DEFAULT 0,
    formula text,
    remark text,
    editable boolean,
    current_amount numeric(14,2) DEFAULT 0,
    year_amount numeric(14,2) DEFAULT 0,
    sort integer DEFAULT 0,
    category integer DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    to_period integer DEFAULT 0,
    type integer DEFAULT 0,
    level integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_closing; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_closing (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    period_end boolean,
    subject_id bigint DEFAULT 0,
    formula_rule integer DEFAULT 0,
    time_type integer DEFAULT 0,
    voucher_word_id bigint DEFAULT 0,
    digest text,
    voucher_type integer DEFAULT 0,
    prior_year_adjustment_subject_id bigint DEFAULT 0,
    adjustment_closing_subject_id bigint DEFAULT 0,
    other_closing_subject_id bigint DEFAULT 0,
    reverse_balance boolean,
    type integer DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    closing_day integer DEFAULT 0,
    subject_rules text,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_closing_period; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_closing_period (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    closing_time timestamp without time zone,
    account_set_id bigint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_closing_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_closing_template (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    account_set_id bigint DEFAULT 0,
    preset_code text,
    name text,
    category integer DEFAULT 0,
    period_end boolean,
    subject_id bigint DEFAULT 0,
    formula_rule integer DEFAULT 0,
    time_type integer DEFAULT 0,
    subject_rules text,
    sort integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_closing_voucher; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_closing_voucher (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    closing_id bigint DEFAULT 0,
    voucher_id bigint DEFAULT 0,
    voucher_time timestamp without time zone,
    amount numeric(14,2) DEFAULT 0,
    closed boolean,
    account_set_id bigint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_currency; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_currency (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    code text,
    name text,
    exchange_rate numeric(14,2) DEFAULT 0,
    standard boolean,
    account_set_id bigint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_digest; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_digest (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    content text,
    account_set_id bigint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_finance_indicator; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_finance_indicator (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    account_set_id bigint DEFAULT 0,
    name text,
    code text,
    type integer DEFAULT 0,
    formula text,
    sort integer DEFAULT 0,
    status integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_finance_parameter; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_finance_parameter (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    account_set_id bigint DEFAULT 0,
    level integer DEFAULT 0,
    subject_code_rule text,
    ledger_balance_mode integer DEFAULT 0,
    deficit_check boolean,
    voucher_review_required boolean,
    asset_period_locked boolean,
    taxpayer_name text,
    taxpayer_number text,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_income_statement_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_income_statement_config (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    row_no integer DEFAULT 0,
    formula text,
    sort integer DEFAULT 0,
    editable boolean,
    account_set_id bigint DEFAULT 0,
    level integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_income_statement_report; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_income_statement_report (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    type integer DEFAULT 0,
    from_period integer DEFAULT 0,
    to_period integer DEFAULT 0,
    name text,
    row_no integer DEFAULT 0,
    formula text,
    sort integer DEFAULT 0,
    editable boolean,
    current_amount numeric(14,2) DEFAULT 0,
    year_amount numeric(14,2) DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    level integer DEFAULT 0,
    settled boolean,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_initial_balance; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_initial_balance (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    subject_id bigint DEFAULT 0,
    auxiliary_accounting boolean,
    opening_amount numeric(14,2) DEFAULT 0,
    opening_quantity numeric(14,2) DEFAULT 0,
    year_debit_amount numeric(14,2) DEFAULT 0,
    year_debit_quantity numeric(14,2) DEFAULT 0,
    year_credit_amount numeric(14,2) DEFAULT 0,
    year_credit_quantity numeric(14,2) DEFAULT 0,
    year_opening_amount numeric(14,2) DEFAULT 0,
    year_opening_quantity numeric(14,2) DEFAULT 0,
    profit_loss_amount numeric(14,2) DEFAULT 0,
    profit_loss_quantity numeric(14,2) DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    assist_balances text,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_report_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_report_template (
    id bigint NOT NULL,
    name text,
    row_no integer DEFAULT 0,
    formula text,
    remark text,
    editable boolean,
    sort integer DEFAULT 0,
    row_id integer DEFAULT 0,
    type integer DEFAULT 0,
    category integer DEFAULT 0,
    level integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_subject; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_subject (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    code text,
    name text,
    parent_id bigint DEFAULT 0,
    type integer DEFAULT 0,
    category integer DEFAULT 0,
    balance_direction integer DEFAULT 0,
    quantity_unit text,
    cash boolean,
    status integer DEFAULT 0,
    level integer DEFAULT 0,
    quantity_accounting boolean,
    account_set_id bigint DEFAULT 0,
    auxiliary_type_ids text,
    currency_ids text,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_subject_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_subject_template (
    id bigint NOT NULL,
    code text,
    name text,
    parent_id bigint DEFAULT 0,
    type integer DEFAULT 0,
    category integer DEFAULT 0,
    balance_direction integer DEFAULT 0,
    quantity_unit text,
    cash boolean,
    status integer DEFAULT 0,
    level integer DEFAULT 0,
    quantity_accounting boolean,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_voucher; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_voucher (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    voucher_word_id bigint DEFAULT 0,
    voucher_number integer DEFAULT 0,
    voucher_time timestamp without time zone,
    attachment_urls text,
    attachment_count integer DEFAULT 0,
    debit_amount numeric(14,2) DEFAULT 0,
    credit_amount numeric(14,2) DEFAULT 0,
    total numeric(14,2) DEFAULT 0,
    status integer DEFAULT 0,
    reviewer_user_id bigint DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_voucher_entry; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_voucher_entry (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    digest text,
    subject_name text,
    quantity numeric(14,2) DEFAULT 0,
    debit_amount numeric(14,2) DEFAULT 0,
    credit_amount numeric(14,2) DEFAULT 0,
    voucher_id bigint DEFAULT 0,
    subject_code text,
    sort integer DEFAULT 0,
    subject_id bigint DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    unit_price numeric(14,2) DEFAULT 0,
    assist_combination_id bigint DEFAULT 0,
    auxiliaries text,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_voucher_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_voucher_template (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    category_id bigint DEFAULT 0,
    entries text,
    account_set_id bigint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_voucher_template_category; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_voucher_template_category (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    account_set_id bigint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: fms_voucher_word; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fms_voucher_word (
    tenant_id bigint DEFAULT 0 NOT NULL,
    id bigint NOT NULL,
    name text,
    print_title text,
    default_status boolean,
    sort integer DEFAULT 0,
    account_set_id bigint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: iot_alert_event; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_alert_event (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    rule_id bigint NOT NULL,
    rule_name character varying(64),
    object_type smallint,
    object_id bigint,
    object_name character varying(128),
    level smallint DEFAULT 2 NOT NULL,
    message character varying(512),
    trigger_value character varying(64),
    notify_status smallint DEFAULT 0 NOT NULL,
    notify_error character varying(512),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: TABLE iot_alert_event; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_alert_event IS 'IoT 告警事件日志（只增不改不删，只有 create_time）';


--
-- Name: COLUMN iot_alert_event.object_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_alert_event.object_type IS '1 实例 2 设备';


--
-- Name: COLUMN iot_alert_event.trigger_value; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_alert_event.trigger_value IS '触发时的实际取值';


--
-- Name: COLUMN iot_alert_event.notify_status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_alert_event.notify_status IS '0 无需通知 1 已发送 2 未配置 webhook 3 发送失败';


--
-- Name: iot_alert_rule; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_alert_rule (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    type smallint NOT NULL,
    target_id bigint,
    operator character varying(8),
    threshold numeric(18,4),
    level smallint DEFAULT 2 NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    notify_channel smallint DEFAULT 1 NOT NULL,
    remark character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE iot_alert_rule; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_alert_rule IS 'IoT 告警规则（实例离线 / 设备离线 / 设备数值阈值）';


--
-- Name: COLUMN iot_alert_rule.type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_alert_rule.type IS '1 实例离线 2 设备离线 3 设备数值阈值';


--
-- Name: COLUMN iot_alert_rule.target_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_alert_rule.target_id IS 'type=1 时为实例 id；type=2/3 时为设备 id；NULL 表示全部';


--
-- Name: COLUMN iot_alert_rule.operator; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_alert_rule.operator IS '数值阈值比较符：gt / gte / lt / lte / eq';


--
-- Name: COLUMN iot_alert_rule.threshold; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_alert_rule.threshold IS '数值阈值（numeric，应用层用 BigDecimal 比较）';


--
-- Name: COLUMN iot_alert_rule.level; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_alert_rule.level IS '事件级别：1 提醒 2 警告 3 严重';


--
-- Name: COLUMN iot_alert_rule.notify_channel; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_alert_rule.notify_channel IS '1 群机器人 Webhook';


--
-- Name: iot_device; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_device (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    instance_id bigint NOT NULL,
    entity_id character varying(128) NOT NULL,
    friendly_name character varying(128),
    domain character varying(32),
    device_class character varying(64),
    area_name character varying(64),
    manufacturer character varying(64),
    model character varying(64),
    product_id bigint,
    project_id bigint,
    room_name character varying(64),
    state character varying(64),
    attributes jsonb,
    available boolean DEFAULT true NOT NULL,
    last_changed timestamp without time zone,
    last_synced timestamp without time zone,
    remark character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL,
    is_virtual boolean DEFAULT false NOT NULL
);


--
-- Name: TABLE iot_device; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_device IS 'HA 设备实体（本地状态影子，非实时）';


--
-- Name: COLUMN iot_device.entity_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_device.entity_id IS 'HA 实体 ID，如 light.ke_ting_zhu_deng';


--
-- Name: COLUMN iot_device.product_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_device.product_id IS '关联本地产品库，同步不覆盖';


--
-- Name: COLUMN iot_device.project_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_device.project_id IS '关联项目，同步不覆盖';


--
-- Name: COLUMN iot_device.room_name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_device.room_name IS '方案里的房间名，同步不覆盖';


--
-- Name: COLUMN iot_device.state; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_device.state IS '状态快照，真实状态以 HA 为准';


--
-- Name: COLUMN iot_device.attributes; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_device.attributes IS 'HA 返回的 attributes 原文 JSON';


--
-- Name: COLUMN iot_device.last_synced; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_device.last_synced IS '本地最后一次回源时间，用来判断快照有多旧';


--
-- Name: COLUMN iot_device.is_virtual; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_device.is_virtual IS '虚拟设备：状态来自模拟器而非 HA；画布上与真实设备视觉一致';


--
-- Name: iot_dispatch; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_dispatch (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    scene_id bigint NOT NULL,
    instance_id bigint NOT NULL,
    project_id bigint,
    payload jsonb NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    total_actions integer DEFAULT 0 NOT NULL,
    success_actions integer DEFAULT 0 NOT NULL,
    failed_actions integer DEFAULT 0 NOT NULL,
    result jsonb,
    error_msg character varying(1024),
    remark character varying(255),
    operator character varying(64),
    dispatched_at timestamp without time zone,
    finished_at timestamp without time zone,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE iot_dispatch; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_dispatch IS 'IoT 场景下发记录（审计凭据：只增不改不删，重试另建一条）';


--
-- Name: COLUMN iot_dispatch.payload; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_dispatch.payload IS '实际下发的动作 JSON（变量已替换），创建后不可修改';


--
-- Name: COLUMN iot_dispatch.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_dispatch.status IS '0 待下发 1 下发中 2 成功 3 部分失败 4 全部失败';


--
-- Name: COLUMN iot_dispatch.result; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_dispatch.result IS '每条动作的执行结果 JSON，执行完回填一次';


--
-- Name: COLUMN iot_dispatch.remark; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_dispatch.remark IS '备注，重试记录写「重试自 #原id」';


--
-- Name: iot_frp_server; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_frp_server (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    server_addr character varying(128) NOT NULL,
    server_port integer DEFAULT 7000 NOT NULL,
    dashboard_port integer,
    auth_token character varying(128),
    vhost_http_port integer,
    remote_port_start integer DEFAULT 20000 NOT NULL,
    remote_port_end integer DEFAULT 20999 NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    remark character varying(256),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE iot_frp_server; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_frp_server IS 'frp 服务端配置（每个 HA 客户端连到这里）';


--
-- Name: iot_ha_instance; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_ha_instance (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    base_url character varying(256) NOT NULL,
    access_token character varying(512),
    location character varying(128),
    version character varying(32),
    status smallint DEFAULT 0 NOT NULL,
    last_heartbeat timestamp without time zone,
    last_error character varying(512),
    frp_config jsonb,
    remark character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL,
    project_id bigint,
    space_id bigint,
    local_url character varying(256),
    access_url character varying(256),
    frp_enabled boolean DEFAULT false NOT NULL,
    frp_server_id bigint,
    frp_remote_port integer,
    frp_status smallint DEFAULT 0 NOT NULL,
    frp_last_seen timestamp without time zone,
    CONSTRAINT ck_iot_ha_instance_base_url CHECK (((base_url)::text ~* '^(https?|virtual)://'::text))
);


--
-- Name: TABLE iot_ha_instance; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_ha_instance IS 'Home Assistant 实例（一个租户可挂多套）';


--
-- Name: COLUMN iot_ha_instance.name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.name IS '实例名，同租户内唯一，如「总部 HA」';


--
-- Name: COLUMN iot_ha_instance.base_url; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.base_url IS 'HA 根地址，不带结尾斜杠，如 http://127.0.0.1:8123';


--
-- Name: COLUMN iot_ha_instance.access_token; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.access_token IS '长期访问令牌明文（调 HA 必须用原文）；对外接口一律只回掩码';


--
-- Name: COLUMN iot_ha_instance.location; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.location IS '部署位置，如「演示机房」';


--
-- Name: COLUMN iot_ha_instance.version; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.version IS 'HA 版本，连接测试成功时从 /api/config 自动回填';


--
-- Name: COLUMN iot_ha_instance.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.status IS '0 未连接 1 在线 2 离线（网络不通） 3 异常（通但配置错）';


--
-- Name: COLUMN iot_ha_instance.last_heartbeat; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.last_heartbeat IS '最近一次连接成功时间；失败不覆盖，避免分不清刚挂的还是挂了一周';


--
-- Name: COLUMN iot_ha_instance.last_error; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.last_error IS '最近一次失败原因，成功后清空为 NULL';


--
-- Name: COLUMN iot_ha_instance.frp_config; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.frp_config IS 'frp 反向代理配置：{serverAddr,serverPort,remotePort,localIp,localPort,proxyName,config}';


--
-- Name: COLUMN iot_ha_instance.local_url; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.local_url IS 'HA 所在内网的访问地址，frp 客户端用';


--
-- Name: COLUMN iot_ha_instance.access_url; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.access_url IS '服务端实际访问地址：直连=local_url，frp=http://{server_addr}:{remote_port}';


--
-- Name: COLUMN iot_ha_instance.frp_remote_port; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_ha_instance.frp_remote_port IS '该客户端在 frps 上占用的端口';


--
-- Name: iot_hall_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_hall_config (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    instance_id bigint,
    tv_entity_id character varying(128) DEFAULT NULL::character varying,
    tts_entity_id character varying(128) DEFAULT NULL::character varying,
    tts_domain character varying(32) DEFAULT 'xiaomi_miot'::character varying,
    tts_service character varying(32) DEFAULT 'intelligent_speaker'::character varying,
    tts_param character varying(32) DEFAULT 'text'::character varying,
    cast_url character varying(512) DEFAULT NULL::character varying,
    enabled smallint DEFAULT 1 NOT NULL,
    remark character varying(255) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: COLUMN iot_hall_config.tv_entity_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_hall_config.tv_entity_id IS '电视实体（HA androidtv 集成生成），投屏时对它执行 androidtv.adb_command';


--
-- Name: COLUMN iot_hall_config.tts_entity_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_hall_config.tts_entity_id IS '播报设备实体：智能音箱或支持 TTS 的电视';


--
-- Name: COLUMN iot_hall_config.cast_url; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_hall_config.cast_url IS '演示页地址模板，{planId} 占位；留空用平台地址拼接';


--
-- Name: iot_instance_grant; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_instance_grant (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    instance_id bigint NOT NULL,
    user_id bigint NOT NULL,
    grant_level smallint DEFAULT 1 NOT NULL,
    expire_time timestamp without time zone,
    remark character varying(256),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE iot_instance_grant; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_instance_grant IS 'HA 实例的账号级授权';


--
-- Name: COLUMN iot_instance_grant.grant_level; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_instance_grant.grant_level IS '1 查看 2 控制 3 管理';


--
-- Name: COLUMN iot_instance_grant.expire_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_instance_grant.expire_time IS '授权到期时间，为空表示长期有效';


--
-- Name: iot_scene; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_scene (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    category character varying(32) DEFAULT '自定义'::character varying,
    description character varying(512) DEFAULT ''::character varying,
    definition jsonb NOT NULL,
    variables jsonb DEFAULT '{}'::jsonb,
    status smallint DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL,
    trigger jsonb,
    last_fire_time timestamp without time zone,
    cooldown_seconds integer DEFAULT 0 NOT NULL
);


--
-- Name: TABLE iot_scene; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_scene IS 'IoT 场景模板（动作列表整存整取，可编辑）';


--
-- Name: COLUMN iot_scene.category; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_scene.category IS '回家 / 离家 / 观影 / 睡眠 / 会客 / 自定义';


--
-- Name: COLUMN iot_scene.definition; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_scene.definition IS '动作列表 JSON：{"actions":[{"entityId","domain","service","data","delayMs"}]}';


--
-- Name: COLUMN iot_scene.variables; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_scene.variables IS '可变参数定义 JSON：{"name":{"label","type","default"}}';


--
-- Name: COLUMN iot_scene.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_scene.status IS '0 草稿 1 已发布 2 已停用';


--
-- Name: COLUMN iot_scene.trigger; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_scene.trigger IS '触发条件 JSON，NULL 表示只能手动下发：{"type":"state_threshold","entityId","operator","value","forSeconds","cooldownSeconds"}';


--
-- Name: COLUMN iot_scene.last_fire_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_scene.last_fire_time IS '最近一次由触发条件自动下发的时间，同时用于冷却判断与多实例抢锁';


--
-- Name: COLUMN iot_scene.cooldown_seconds; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_scene.cooldown_seconds IS '默认冷却秒数，触发条件里的 cooldownSeconds 优先';


--
-- Name: iot_scene_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_scene_template (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    code character varying(64) NOT NULL,
    name character varying(64) NOT NULL,
    category character varying(32) DEFAULT 'life'::character varying NOT NULL,
    description character varying(255),
    icon_key character varying(64),
    actions_json text NOT NULL,
    sort integer DEFAULT 100 NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64),
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE iot_scene_template; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_scene_template IS '场景模板（配方）：应用到项目后生成 iot_scene';


--
-- Name: COLUMN iot_scene_template.tenant_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_scene_template.tenant_id IS '0=平台级模板，全租户共享；>0=租户自建';


--
-- Name: COLUMN iot_scene_template.actions_json; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_scene_template.actions_json IS '动作配方，entityId 用 target 选择器代替，应用时解析';


--
-- Name: iot_space; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.iot_space (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    project_id bigint NOT NULL,
    parent_id bigint DEFAULT 0 NOT NULL,
    name character varying(64) NOT NULL,
    space_type smallint DEFAULT 4 NOT NULL,
    path character varying(512) DEFAULT ''::character varying NOT NULL,
    level smallint DEFAULT 1 NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    remark character varying(256),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE iot_space; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.iot_space IS '部署空间树（项目下的城市/楼栋/楼层/房间）';


--
-- Name: COLUMN iot_space.space_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_space.space_type IS '1 城市 2 楼栋 3 楼层 4 房间 9 其他';


--
-- Name: COLUMN iot_space.path; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.iot_space.path IS '物化路径 /1/5/12/，查子树用前缀匹配';


--
-- Name: kb_chunk; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.kb_chunk (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    brand_id bigint,
    doc_id bigint NOT NULL,
    chunk_index integer NOT NULL,
    content text NOT NULL,
    heading_path character varying(500),
    char_count integer,
    embedding public.vector(1536),
    create_time timestamp without time zone DEFAULT now() NOT NULL
);


--
-- Name: TABLE kb_chunk; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.kb_chunk IS '知识库分块：正文 + 向量，重建索引时按 doc_id 物理删除重插';


--
-- Name: COLUMN kb_chunk.embedding; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.kb_chunk.embedding IS '1536 维向量，维度由 kb_embedding_config.dimensions 决定，改维度必须重建整列';


--
-- Name: kb_document; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.kb_document (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    brand_id bigint,
    name character varying(255) NOT NULL,
    file_url character varying(500) NOT NULL,
    file_type character varying(20),
    file_size bigint,
    page_count integer,
    char_count integer,
    chunk_count integer DEFAULT 0 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    error_msg character varying(500),
    enabled smallint DEFAULT 1 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE kb_document; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.kb_document IS '知识库文档：上传的原始文件与解析/向量化状态';


--
-- Name: COLUMN kb_document.brand_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.kb_document.brand_id IS '归属品牌；NULL 表示全租户公共知识';


--
-- Name: COLUMN kb_document.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.kb_document.status IS '0待解析 1解析中 2向量化中 3就绪 4失败 5扫描件不支持';


--
-- Name: COLUMN kb_document.enabled; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.kb_document.enabled IS '1 参与检索 0 暂停使用';


--
-- Name: kb_embedding_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.kb_embedding_config (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    provider character varying(32) DEFAULT 'qwen'::character varying NOT NULL,
    base_url character varying(255) NOT NULL,
    api_key character varying(512),
    model character varying(128) NOT NULL,
    dimensions integer DEFAULT 1536 NOT NULL,
    batch_size integer DEFAULT 10 NOT NULL,
    enabled smallint DEFAULT 1 NOT NULL,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE kb_embedding_config; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.kb_embedding_config IS 'embedding 服务配置：每租户一行，独立于 agent_llm_config';


--
-- Name: COLUMN kb_embedding_config.dimensions; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.kb_embedding_config.dimensions IS '必须与 kb_chunk.embedding 的维度一致，改这里要一起重建列';


--
-- Name: mkt_game_activity; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.mkt_game_activity (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    name character varying(128) NOT NULL,
    type smallint DEFAULT 3 NOT NULL,
    start_date date,
    end_date date,
    status smallint DEFAULT 0 NOT NULL,
    sign_points integer DEFAULT 1 NOT NULL,
    streak_bonus character varying(255) DEFAULT NULL::character varying,
    draw_cost integer DEFAULT 0 NOT NULL,
    remark character varying(255) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: mkt_game_draw; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.mkt_game_draw (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    activity_id bigint NOT NULL,
    openid character varying(64) NOT NULL,
    prize_id bigint,
    prize_name character varying(64) DEFAULT NULL::character varying,
    prize_type smallint,
    points integer DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: mkt_game_prize; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.mkt_game_prize (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    activity_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    prize_type smallint DEFAULT 1 NOT NULL,
    points integer DEFAULT 0 NOT NULL,
    total integer DEFAULT 0 NOT NULL,
    remaining integer DEFAULT 0 NOT NULL,
    weight integer DEFAULT 100 NOT NULL,
    icon_svg text,
    sort integer DEFAULT 0 NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    icon_name character varying(64) DEFAULT NULL::character varying
);


--
-- Name: COLUMN mkt_game_prize.weight; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.mkt_game_prize.weight IS '相对权重，非百分比：可中奖奖品的权重之和做轮盘';


--
-- Name: COLUMN mkt_game_prize.icon_svg; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.mkt_game_prize.icon_svg IS '自绘 SVG 源码；不使用任何第三方图片素材，规避版权风险';


--
-- Name: COLUMN mkt_game_prize.icon_name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.mkt_game_prize.icon_name IS '图标名（Iconify 集合，如 mdi:cup）。优先于 icon_svg 使用：MDI 是 Apache 2.0 可商用矢量图标，比手画几何图含义准确';


--
-- Name: mkt_game_sign; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.mkt_game_sign (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    activity_id bigint NOT NULL,
    openid character varying(64) NOT NULL,
    sign_date date NOT NULL,
    streak integer DEFAULT 1 NOT NULL,
    points integer DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: mkt_game_user; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.mkt_game_user (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    activity_id bigint NOT NULL,
    openid character varying(64) NOT NULL,
    nickname character varying(64) DEFAULT NULL::character varying,
    points integer DEFAULT 0 NOT NULL,
    draw_chances integer DEFAULT 0 NOT NULL,
    sign_days integer DEFAULT 0 NOT NULL,
    last_sign_date date,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: COLUMN mkt_game_user.draw_chances; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.mkt_game_user.draw_chances IS '抽奖次数：签到一次 +1，抽奖一次 -1';


--
-- Name: plan_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_config (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    install_fee_mode smallint DEFAULT 1 NOT NULL,
    install_fee_value numeric(12,2) DEFAULT 0 NOT NULL,
    debug_fee_mode smallint DEFAULT 1 NOT NULL,
    debug_fee_value numeric(12,2) DEFAULT 0 NOT NULL,
    discount_enabled boolean DEFAULT true NOT NULL,
    show_cost_to_salesman boolean DEFAULT true NOT NULL,
    min_gross_rate numeric(5,2),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE plan_config; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_config IS '配单配置（租户级单行）：安装/调试费算法、折扣开关、成本可见性、最低毛利率';


--
-- Name: COLUMN plan_config.install_fee_mode; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_config.install_fee_mode IS '安装费计算方式：1 按产品数 2 按金额比例 3 固定';


--
-- Name: COLUMN plan_config.install_fee_value; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_config.install_fee_value IS '按产品数=每台金额（0 表示沿用产品档案安装费）；按比例=百分比；固定=整单金额';


--
-- Name: COLUMN plan_config.debug_fee_mode; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_config.debug_fee_mode IS '调试费计算方式：1 按产品数 2 按金额比例 3 固定';


--
-- Name: COLUMN plan_config.debug_fee_value; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_config.debug_fee_value IS '同 install_fee_value 的口径';


--
-- Name: COLUMN plan_config.discount_enabled; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_config.discount_enabled IS 'FALSE 时算价忽略折扣';


--
-- Name: COLUMN plan_config.show_cost_to_salesman; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_config.show_cost_to_salesman IS 'FALSE 时非超管在方案成本里看不到成本与毛利';


--
-- Name: COLUMN plan_config.min_gross_rate; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_config.min_gross_rate IS '最低毛利率（%），算价结果低于它时带 warn 标记；NULL 表示不预警';


--
-- Name: plan_doc; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_doc (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    theme character varying(16) DEFAULT 'A'::character varying NOT NULL,
    version_no integer DEFAULT 1 NOT NULL,
    reviewed_version integer DEFAULT 0 NOT NULL,
    pages jsonb DEFAULT '[]'::jsonb NOT NULL,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: plan_floorplan; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_floorplan (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    name character varying(64),
    image_url character varying(512),
    image_width integer,
    image_height integer,
    scale_ratio numeric(10,4),
    floor_index integer DEFAULT 1,
    sort integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    pixels_per_meter numeric(10,4),
    ceiling_height numeric(4,2) DEFAULT 2.80 NOT NULL,
    crop_x numeric(10,2),
    crop_y numeric(10,2),
    crop_w numeric(10,2),
    crop_h numeric(10,2),
    render_image_light character varying(512),
    render_image_dark character varying(512),
    furniture_json text,
    designer_json text
);


--
-- Name: TABLE plan_floorplan; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_floorplan IS '方案户型图（底图），一个方案可多张';


--
-- Name: COLUMN plan_floorplan.image_width; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.image_width IS '原图像素宽（不是显示宽）。点位/轮廓坐标均以原图左上角为原点';


--
-- Name: COLUMN plan_floorplan.image_height; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.image_height IS '原图像素高';


--
-- Name: COLUMN plan_floorplan.scale_ratio; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.scale_ratio IS '比例尺：1 米等于多少像素，用于把像素轮廓换算成实际面积；NULL 表示未标定';


--
-- Name: COLUMN plan_floorplan.pixels_per_meter; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.pixels_per_meter IS '比例尺：原图像素 / 真实米。用户在图上点两点并输入实际距离后算出；NULL = 未标定';


--
-- Name: COLUMN plan_floorplan.ceiling_height; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.ceiling_height IS '楼层净高（米），决定光斑直径；默认 2.80';


--
-- Name: COLUMN plan_floorplan.crop_x; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.crop_x IS '裁剪起点 X（原图像素）；四列全空 = 前端自动检测';


--
-- Name: COLUMN plan_floorplan.crop_w; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.crop_w IS '裁剪宽度（原图像素）';


--
-- Name: COLUMN plan_floorplan.render_image_light; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.render_image_light IS '浅色主题用的户型渲染图（装修彩图）';


--
-- Name: COLUMN plan_floorplan.render_image_dark; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.render_image_dark IS '深色主题用的户型渲染图（装修彩图）';


--
-- Name: COLUMN plan_floorplan.furniture_json; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.furniture_json IS '家具清单 JSON（外部设计器 furniture 数组原样存储；3D 舞台解析渲染，不拆表）';


--
-- Name: COLUMN plan_floorplan.designer_json; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan.designer_json IS '设计器原始方案 JSON（整份原文；客户展示页注入设计器 localStorage 用。注意：分享接口下发前会经 DesignerJsonSanitizer 裁剪经营字段）';


--
-- Name: plan_floorplan_variant; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_floorplan_variant (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    plan_id bigint NOT NULL,
    floorplan_id bigint NOT NULL,
    style character varying(24) NOT NULL,
    name character varying(64) NOT NULL,
    image_url character varying(512) NOT NULL,
    image_width integer,
    image_height integer,
    source character varying(16) DEFAULT 'builtin'::character varying NOT NULL,
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64),
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE plan_floorplan_variant; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_floorplan_variant IS '户型图的风格变体：同一张底图的多种呈现，挑一个应用为画布底图';


--
-- Name: COLUMN plan_floorplan_variant.style; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan_variant.style IS 'original / blueprint / sketch / warm / dark / ai:<模型名>';


--
-- Name: COLUMN plan_floorplan_variant.source; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_floorplan_variant.source IS 'builtin 服务端滤镜 / ai 外部生图';


--
-- Name: plan_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_item (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    room_id bigint,
    product_id bigint NOT NULL,
    quantity integer DEFAULT 1 NOT NULL,
    origin_price numeric(12,2) DEFAULT 0 NOT NULL,
    final_price numeric(12,2) DEFAULT 0 NOT NULL,
    amount numeric(12,2) DEFAULT 0 NOT NULL,
    is_gift boolean DEFAULT false NOT NULL,
    remark character varying(255),
    sort integer DEFAULT 0,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    device_id bigint,
    pos_x numeric(10,2),
    pos_y numeric(10,2),
    point_type smallint,
    rotation integer DEFAULT 0,
    icon_key character varying(64),
    point_size smallint,
    local_state jsonb
);


--
-- Name: COLUMN plan_item.device_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_item.device_id IS '绑定的真实设备（iot_device.id）；NULL 表示纯展示点位，没有可读状态';


--
-- Name: COLUMN plan_item.pos_x; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_item.pos_x IS '点位中心横坐标（原图像素，相对图片左上角）；NULL 表示未放置';


--
-- Name: COLUMN plan_item.point_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_item.point_type IS '1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他';


--
-- Name: COLUMN plan_item.rotation; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_item.rotation IS '图标旋转角度（0-359，顺时针）';


--
-- Name: COLUMN plan_item.icon_key; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_item.icon_key IS '前端图标标识，如 light-ceiling；为空时前端按 point_type 兜底';


--
-- Name: COLUMN plan_item.point_size; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_item.point_size IS '点位在画布上的显示尺寸（px，按原图像素）；NULL = 用默认 22px';


--
-- Name: COLUMN plan_item.local_state; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_item.local_state IS '未绑 HA 实体时的本地状态（虚拟设备）；绑了实体时以设备回读为准，此字段忽略';


--
-- Name: plan_main; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_main (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint NOT NULL,
    customer_id bigint NOT NULL,
    project_name character varying(128),
    plan_no character varying(32),
    name character varying(128) NOT NULL,
    description character varying(500),
    status smallint DEFAULT 1,
    total_amount numeric(12,2) DEFAULT 0,
    discount numeric(4,2) DEFAULT 1.00,
    final_amount numeric(12,2) DEFAULT 0,
    is_template boolean DEFAULT false NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    sale_order_id bigint,
    sale_order_no character varying(32),
    project_out_id bigint,
    project_out_no character varying(32)
);


--
-- Name: COLUMN plan_main.sale_order_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_main.sale_order_id IS '一键下单生成的销售单 id（为空表示还没下过）';


--
-- Name: COLUMN plan_main.sale_order_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_main.sale_order_no IS '销售单号快照，报错与列表展示用，免二次查询';


--
-- Name: COLUMN plan_main.project_out_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_main.project_out_id IS '一键下单生成的项目出货单 id';


--
-- Name: COLUMN plan_main.project_out_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_main.project_out_no IS '项目出货单号快照';


--
-- Name: plan_material; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_material (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    material_id bigint NOT NULL,
    quantity numeric(12,2) DEFAULT 0 NOT NULL,
    unit_price numeric(12,2) DEFAULT 0 NOT NULL,
    amount numeric(12,2) DEFAULT 0 NOT NULL,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE plan_material; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_material IS '方案配材明细（辅材清单）。金额不计入 plan_main.final_amount —— 辅材按实际用料结算，不参与方案报价。';


--
-- Name: COLUMN plan_material.quantity; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_material.quantity IS '数量，允许小数（线缆按米，3.5 米是常态）';


--
-- Name: COLUMN plan_material.amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_material.amount IS '小计 = quantity × unit_price，由服务端计算后落库';


--
-- Name: plan_opening; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_opening (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    plan_id bigint NOT NULL,
    wall_id bigint NOT NULL,
    opening_type smallint DEFAULT 1 NOT NULL,
    offset_ratio numeric(5,4) DEFAULT 0.5 NOT NULL,
    width_px smallint DEFAULT 40 NOT NULL,
    material character varying(32),
    device_id bigint,
    manual_state smallint DEFAULT 0 NOT NULL,
    height_m numeric(4,2),
    sort integer DEFAULT 0 NOT NULL,
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64),
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE plan_opening; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_opening IS '墙上的开口：门/窗/洞；门开合状态决定是否遮挡光与信号';


--
-- Name: COLUMN plan_opening.opening_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_opening.opening_type IS '1 门 / 2 窗 / 3 洞（无门框）';


--
-- Name: COLUMN plan_opening.offset_ratio; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_opening.offset_ratio IS '开口中心在墙段上的位置 0~1（沿墙长比例）。不用绝对坐标：户型图重画/墙加长时绝对坐标会错位，比例位置能跟着走';


--
-- Name: COLUMN plan_opening.width_px; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_opening.width_px IS '开口宽度（原图像素）';


--
-- Name: COLUMN plan_opening.material; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_opening.material IS '门窗材质键；为空时按 opening_type 取默认（门=wood_door，窗=glass）';


--
-- Name: COLUMN plan_opening.device_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_opening.device_id IS '绑定门磁/窗磁（iot_device.id）。开合状态优先读它，离线或未绑时用 manual_state';


--
-- Name: COLUMN plan_opening.manual_state; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_opening.manual_state IS '手动开合：0 关 / 1 开（未绑设备或设备离线时用）';


--
-- Name: COLUMN plan_opening.height_m; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_opening.height_m IS '真实高度（米），可选；3D 与门窗绕射用';


--
-- Name: plan_quote; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_quote (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    quote_no character varying(32) NOT NULL,
    customer_name character varying(64),
    customer_phone character varying(32),
    project_name character varying(128),
    plan_name character varying(128),
    total_amount numeric(12,2),
    discount numeric(4,2),
    final_amount numeric(12,2),
    qr_token character varying(64),
    qr_expire_at timestamp without time zone,
    view_count integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE plan_quote; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_quote IS '【预留未启用】独立报价单主表。当前报价 = plan_item 价格字段 + plan_main 总额，由 PlanDocAssembler 实时汇总；本表 0 引用、0 数据。启用前须先解决与实时算价的口径冲突。';


--
-- Name: plan_quote_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_quote_item (
    id bigint NOT NULL,
    quote_id bigint NOT NULL,
    room_name character varying(64),
    product_name character varying(128),
    brand_name character varying(64),
    origin_price numeric(12,2),
    final_price numeric(12,2),
    quantity integer,
    amount numeric(12,2),
    remark character varying(255)
);


--
-- Name: TABLE plan_quote_item; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_quote_item IS '【预留未启用】独立报价单明细。同上，无代码引用。';


--
-- Name: plan_room; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_room (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    sort integer DEFAULT 0,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    floorplan_id bigint,
    shape_type smallint DEFAULT 1,
    rect_x numeric(10,2),
    rect_y numeric(10,2),
    rect_w numeric(10,2),
    rect_h numeric(10,2),
    polygon jsonb,
    area_sqm numeric(10,2)
);


--
-- Name: COLUMN plan_room.floorplan_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_room.floorplan_id IS '挂在哪张户型图上；NULL 表示还没放置到图上';


--
-- Name: COLUMN plan_room.shape_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_room.shape_type IS '1 矩形 / 2 多边形';


--
-- Name: COLUMN plan_room.polygon; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_room.polygon IS '多边形顶点，jsonb 数组 [{"x":10,"y":20},...]（必须走 JsonbTypeHandler）';


--
-- Name: COLUMN plan_room.area_sqm; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_room.area_sqm IS '实际面积（㎡），由前端按 scale_ratio 算好后传入；NULL 表示未标定比例尺';


--
-- Name: plan_share; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_share (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    plan_id bigint NOT NULL,
    token character varying(48) NOT NULL,
    mode smallint DEFAULT 1 NOT NULL,
    allow_device boolean DEFAULT true NOT NULL,
    expire_time timestamp without time zone,
    view_count integer DEFAULT 0 NOT NULL,
    last_view_time timestamp without time zone,
    status smallint DEFAULT 0 NOT NULL,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    allow_price boolean DEFAULT true NOT NULL
);


--
-- Name: TABLE plan_share; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_share IS '方案客户分享链接';


--
-- Name: COLUMN plan_share.mode; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_share.mode IS '1=演示(只播动画) 2=验收(允许下真机)';


--
-- Name: COLUMN plan_share.allow_device; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_share.allow_device IS '是否允许分享页控制真机，默认否';


--
-- Name: COLUMN plan_share.allow_price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_share.allow_price IS '是否向客户展示报价（关闭则剥离售价，内部备注始终剥离）';


--
-- Name: plan_template_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_template_item (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    template_id bigint NOT NULL,
    room_name character varying(64),
    product_id bigint NOT NULL,
    quantity integer DEFAULT 1 NOT NULL,
    sort integer DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE plan_template_item; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_template_item IS '方案模板预置项（另存为模板时的房间-产品快照，展示用）';


--
-- Name: COLUMN plan_template_item.template_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_template_item.template_id IS '模板方案 id，即 plan_main.id（该行 is_template = TRUE）';


--
-- Name: COLUMN plan_template_item.room_name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_template_item.room_name IS '房间名快照；NULL 表示该产品未分配到房间';


--
-- Name: plan_wall; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.plan_wall (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    plan_id bigint NOT NULL,
    floorplan_id bigint NOT NULL,
    x1 numeric(10,2) NOT NULL,
    y1 numeric(10,2) NOT NULL,
    x2 numeric(10,2) NOT NULL,
    y2 numeric(10,2) NOT NULL,
    wall_type smallint DEFAULT 1 NOT NULL,
    material character varying(32) DEFAULT 'drywall'::character varying NOT NULL,
    thickness_px smallint DEFAULT 6 NOT NULL,
    real_thickness_m numeric(4,3),
    sort integer DEFAULT 0 NOT NULL,
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64),
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    color character varying(16),
    opacity numeric(3,2) DEFAULT 1.00 NOT NULL,
    height_m numeric(4,2) DEFAULT 1.30 NOT NULL
);


--
-- Name: TABLE plan_wall; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.plan_wall IS '墙段：两端点 + 材质；同时用于光照遮挡与信号衰减';


--
-- Name: COLUMN plan_wall.wall_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_wall.wall_type IS '1 内墙 / 2 外墙 / 3 承重墙 / 4 隔断';


--
-- Name: COLUMN plan_wall.material; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_wall.material IS '材质键，见 materials 配置：drywall/brick/concrete/rc/glass/low_e/wood_door/metal_door';


--
-- Name: COLUMN plan_wall.thickness_px; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_wall.thickness_px IS '画布显示厚度（视觉用，不代表真实厚度）';


--
-- Name: COLUMN plan_wall.real_thickness_m; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_wall.real_thickness_m IS '真实厚度（米），可选；信号模型需要时用';


--
-- Name: COLUMN plan_wall.color; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_wall.color IS '墙体填充色（#RRGGBB），空则用主题默认色';


--
-- Name: COLUMN plan_wall.opacity; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_wall.opacity IS '墙体透明度 0.00-1.00';


--
-- Name: COLUMN plan_wall.height_m; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.plan_wall.height_m IS '真实高度（米），3D 与门窗绕射用';


--
-- Name: prd_brand; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_brand (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    logo_url character varying(512),
    country character varying(32),
    agent_level character varying(32),
    industry_rank character varying(32),
    sort integer DEFAULT 0,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: prd_category; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_category (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    parent_id bigint DEFAULT 0,
    name character varying(64) NOT NULL,
    icon_url character varying(512),
    sort integer DEFAULT 0,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    device_domain character varying(32),
    device_icon character varying(64)
);


--
-- Name: COLUMN prd_category.device_domain; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_category.device_domain IS '设备域：light/switch/cover/climate/sensor/media_player/lock 等，同 HA domain；空=不可控';


--
-- Name: COLUMN prd_category.device_icon; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_category.device_icon IS '默认图标（mdi:xxx），点位未单独指定时继承';


--
-- Name: prd_customer_product; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_customer_product (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    customer_id bigint NOT NULL,
    product_id bigint NOT NULL,
    price numeric(12,2),
    recommended boolean DEFAULT false NOT NULL,
    sort integer DEFAULT 0,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE prd_customer_product; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.prd_customer_product IS '客户产品库：业务员给单个客户维护的可用产品清单';


--
-- Name: COLUMN prd_customer_product.price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_customer_product.price IS '客户专属价，NULL 表示按等级取价';


--
-- Name: COLUMN prd_customer_product.recommended; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_customer_product.recommended IS '是否推荐给该客户';


--
-- Name: prd_image_group; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_image_group (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    parent_id bigint,
    sort integer DEFAULT 0,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE prd_image_group; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.prd_image_group IS '产品图片分组（原系统「产品组」）';


--
-- Name: COLUMN prd_image_group.parent_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_image_group.parent_id IS '父分组 id，0 表示顶级；只支持两级';


--
-- Name: COLUMN prd_image_group.sort; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_image_group.sort IS '同级排序，小的在前';


--
-- Name: prd_material; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_material (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(128) NOT NULL,
    model character varying(64),
    unit character varying(16),
    category character varying(32),
    spec character varying(128),
    cost_price numeric(12,2) DEFAULT 0,
    sale_price numeric(12,2) DEFAULT 0,
    supplier_id bigint,
    status smallint DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE prd_material; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.prd_material IS '材料库（辅材：线缆、管材、支架等）';


--
-- Name: COLUMN prd_material.category; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_material.category IS '材料分类，自由文本：线缆 / 管材 / 支架 / 辅材';


--
-- Name: COLUMN prd_material.cost_price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_material.cost_price IS '成本价（采购参考）';


--
-- Name: COLUMN prd_material.sale_price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_material.sale_price IS '售价（配单时默认带出的单价，可改）';


--
-- Name: COLUMN prd_material.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_material.status IS '0 有效 1 停用';


--
-- Name: prd_point_icon; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_point_icon (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    icon_key character varying(64) NOT NULL,
    image_url character varying(512),
    svg_content text,
    point_type smallint DEFAULT 8 NOT NULL,
    sort integer DEFAULT 0,
    enabled boolean DEFAULT true NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL,
    icon_set character varying(32),
    keywords character varying(255),
    is_default boolean DEFAULT false NOT NULL
);


--
-- Name: TABLE prd_point_icon; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.prd_point_icon IS '点位图图标库（产品点位图标主数据）';


--
-- Name: COLUMN prd_point_icon.name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_point_icon.name IS '图标名称，如「吸顶灯」';


--
-- Name: COLUMN prd_point_icon.icon_key; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_point_icon.icon_key IS '英文标识，如 light-ceiling；对应 plan_item.icon_key';


--
-- Name: COLUMN prd_point_icon.image_url; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_point_icon.image_url IS '位图预览地址（走 /infra/file/upload 上传）';


--
-- Name: COLUMN prd_point_icon.svg_content; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_point_icon.svg_content IS 'SVG 源码，image_url 为空时前端渲染它';


--
-- Name: COLUMN prd_point_icon.point_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_point_icon.point_type IS '1 灯 2 开关 3 插座 4 传感器 5 窗帘 6 空调 7 面板 8 其他';


--
-- Name: COLUMN prd_point_icon.enabled; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_point_icon.enabled IS '是否启用；停用后仍可用于历史方案，只是不再出现在新建选择里';


--
-- Name: COLUMN prd_point_icon.icon_set; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_point_icon.icon_set IS '图标集标识，如 mdi；用于筛选与分组';


--
-- Name: COLUMN prd_point_icon.keywords; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_point_icon.keywords IS '搜索关键字，空格分隔，供图标选择器模糊匹配';


--
-- Name: COLUMN prd_point_icon.is_default; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_point_icon.is_default IS '是否为该 point_type 的默认图标';


--
-- Name: prd_price_level; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_price_level (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    code character varying(32) NOT NULL,
    discount_rate numeric(5,4) DEFAULT 1.0000 NOT NULL,
    is_default boolean DEFAULT false NOT NULL,
    sort integer DEFAULT 0,
    status smallint DEFAULT 0,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    CONSTRAINT ck_prd_price_level_discount CHECK (((discount_rate > (0)::numeric) AND (discount_rate <= 1.0000)))
);


--
-- Name: TABLE prd_price_level; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.prd_price_level IS '价格等级（渠道 / 零售两条线的定价档位）';


--
-- Name: COLUMN prd_price_level.code; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_price_level.code IS '等级编码，租户内唯一，统一大写';


--
-- Name: COLUMN prd_price_level.discount_rate; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_price_level.discount_rate IS '折扣率 0.01~1.00，乘最低零售价得到该等级的默认价';


--
-- Name: COLUMN prd_price_level.is_default; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_price_level.is_default IS '是否默认等级；租户内最多一个（部分唯一索引保证）';


--
-- Name: COLUMN prd_price_level.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_price_level.status IS '0 启用 1 停用';


--
-- Name: prd_price_level_price; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_price_level_price (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    price_level_id bigint NOT NULL,
    product_id bigint NOT NULL,
    price numeric(12,2) NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE prd_price_level_price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.prd_price_level_price IS '产品价格等级覆盖价（手工覆盖，缺行表示按折扣率自动算）';


--
-- Name: COLUMN prd_price_level_price.price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_price_level_price.price IS '该产品在该等级下的手工价，优先于「折扣率 × 最低零售价」';


--
-- Name: prd_product; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_product (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(128) NOT NULL,
    model character varying(64),
    barcode character varying(64),
    category_id bigint,
    brand_id bigint,
    unit character varying(16) DEFAULT '个'::character varying,
    market_price numeric(12,2) DEFAULT 0 NOT NULL,
    cost_price numeric(12,2) DEFAULT 0 NOT NULL,
    min_retail_price numeric(12,2),
    level_base_price numeric(12,2),
    install_fee numeric(12,2),
    debug_fee numeric(12,2),
    enable_sn boolean DEFAULT false NOT NULL,
    enable_batch boolean DEFAULT false NOT NULL,
    show_on_map boolean DEFAULT true NOT NULL,
    allow_discount boolean DEFAULT true NOT NULL,
    count_surcharge boolean DEFAULT true NOT NULL,
    image_url character varying(512),
    cad_icon character varying(512),
    intro text,
    base_param text,
    wiring_plan text,
    status smallint DEFAULT 0,
    is_common boolean DEFAULT false NOT NULL,
    is_package boolean DEFAULT false NOT NULL,
    multi_attr boolean DEFAULT false NOT NULL,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    scope smallint DEFAULT 1 NOT NULL,
    point_icon_id bigint
);


--
-- Name: COLUMN prd_product.scope; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product.scope IS '1 本租户私有 2 公开（所有租户可见，仅平台可改）';


--
-- Name: COLUMN prd_product.point_icon_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product.point_icon_id IS '点位图标 prd_point_icon.id；为空表示未选，设计器按 point_type 兜底';


--
-- Name: prd_product_3d_model; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_product_3d_model (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    product_id bigint NOT NULL,
    category_id bigint,
    lod smallint DEFAULT 1 NOT NULL,
    file_url character varying(500) NOT NULL,
    file_hash character(64) NOT NULL,
    file_size integer NOT NULL,
    triangles integer,
    bbox text,
    material_style character varying(32) DEFAULT 'default'::character varying NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    remark character varying(200),
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64),
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE prd_product_3d_model; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.prd_product_3d_model IS '产品 3D 模型资产（多 LOD，按品类共享低模 + 单品精模）';


--
-- Name: COLUMN prd_product_3d_model.lod; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product_3d_model.lod IS '1=品类共享低模(≤100KB/≤2000面) 2=单品精模(≤500KB/≤15000面)';


--
-- Name: COLUMN prd_product_3d_model.file_hash; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product_3d_model.file_hash IS 'sha256，用于去重与不可变长缓存';


--
-- Name: COLUMN prd_product_3d_model.bbox; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product_3d_model.bbox IS 'JSON {w,d,h} 单位米，来自 GLB POSITION accessor 的 min/max';


--
-- Name: COLUMN prd_product_3d_model.material_style; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product_3d_model.material_style IS '同一几何可换材质重出：default/glass/white';


--
-- Name: prd_product_image; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prd_product_image (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    product_id bigint NOT NULL,
    url character varying(500) NOT NULL,
    image_type smallint DEFAULT 5 NOT NULL,
    group_id bigint,
    sort integer DEFAULT 0 NOT NULL,
    file_size integer,
    width integer,
    height integer,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE prd_product_image; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.prd_product_image IS '产品图片（一个产品多张）';


--
-- Name: COLUMN prd_product_image.url; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product_image.url IS '图片地址（只存 URL，不搬文件）';


--
-- Name: COLUMN prd_product_image.image_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product_image.image_type IS '1 主图 2 场景图 3 参数图 4 安装图 5 其他';


--
-- Name: COLUMN prd_product_image.group_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product_image.group_id IS '冗余的图片分组 id，方便按组筛选';


--
-- Name: COLUMN prd_product_image.sort; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product_image.sort IS '组内/产品内排序，小的在前';


--
-- Name: COLUMN prd_product_image.file_size; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prd_product_image.file_size IS '文件字节数，前端上传时带过来，可空';


--
-- Name: prj_project; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prj_project (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint NOT NULL,
    project_no character varying(32),
    name character varying(128) NOT NULL,
    customer_id bigint,
    plan_id bigint,
    contract_id bigint,
    template_id bigint,
    manager_id bigint,
    status smallint DEFAULT 1,
    start_date date,
    plan_end_date date,
    address character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    contract_no character varying(64),
    sign_time timestamp without time zone,
    sign_status smallint DEFAULT 1 NOT NULL
);


--
-- Name: COLUMN prj_project.contract_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prj_project.contract_id IS '关联电子合同 ele_contract.id；为空即未签约（并发占位判据）';


--
-- Name: COLUMN prj_project.create_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prj_project.create_time IS '项目建档时间；项目收支页的「签约时间」口径就取它（本表没有独立的签约日期列）';


--
-- Name: COLUMN prj_project.contract_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prj_project.contract_no IS '冗余的合同编号，列表页直接展示，点进去再按 id 查';


--
-- Name: COLUMN prj_project.sign_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prj_project.sign_time IS '签约完成时间（合同 status 变 3 的时刻），月度签约数按它统计';


--
-- Name: COLUMN prj_project.sign_status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.prj_project.sign_status IS '签约状态：1 未签约 2 签约中 3 已签约';


--
-- Name: prj_task; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prj_task (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    project_id bigint NOT NULL,
    stage_name character varying(64) NOT NULL,
    stage_sort integer DEFAULT 0,
    action character varying(16) NOT NULL,
    action_sort integer NOT NULL,
    status smallint DEFAULT 0,
    owner_id bigint,
    participants bigint[],
    start_time timestamp without time zone,
    end_time timestamp without time zone,
    remark character varying(255),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: prj_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prj_template (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(64) NOT NULL,
    stages jsonb NOT NULL,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: pur_approval_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pur_approval_log (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    doc_type smallint NOT NULL,
    doc_id bigint NOT NULL,
    doc_no character varying(32),
    action smallint NOT NULL,
    operator_id bigint,
    opinion character varying(255),
    amount_before numeric(14,2),
    amount_after numeric(14,2),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE pur_approval_log; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.pur_approval_log IS '采购板块审批留痕（要货单/采购单/合同共用）';


--
-- Name: COLUMN pur_approval_log.doc_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_approval_log.doc_type IS '1 要货单 2 采购单 3 合同';


--
-- Name: COLUMN pur_approval_log.action; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_approval_log.action IS '1 提交 2 通过 3 驳回 4 转采购 5 入库 6 作废 7 金额变更 8 生效 9 完结 10 终止 11 关联采购单';


--
-- Name: COLUMN pur_approval_log.amount_before; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_approval_log.amount_before IS '金额变更前（仅 action=7 使用）';


--
-- Name: COLUMN pur_approval_log.amount_after; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_approval_log.amount_after IS '金额变更后（仅 action=7 使用）';


--
-- Name: pur_contract; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pur_contract (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    contract_no character varying(32) NOT NULL,
    supplier_id bigint NOT NULL,
    amount numeric(14,2) DEFAULT 0 NOT NULL,
    used_amount numeric(14,2) DEFAULT 0 NOT NULL,
    sign_date date,
    valid_from date,
    valid_to date,
    attachment_url character varying(512),
    status smallint DEFAULT 1 NOT NULL,
    remark character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE pur_contract; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.pur_contract IS '采购合同';


--
-- Name: COLUMN pur_contract.amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_contract.amount IS '合同金额上限，关联采购单累计金额不得超过它';


--
-- Name: COLUMN pur_contract.used_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_contract.used_amount IS '已关联采购单金额合计（不含已取消的采购单），Service 重算';


--
-- Name: COLUMN pur_contract.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_contract.status IS '1 草稿 2 生效 3 已完结 4 已终止';


--
-- Name: pur_order; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pur_order (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint NOT NULL,
    order_no character varying(32),
    supplier_id bigint NOT NULL,
    warehouse_id bigint,
    status smallint DEFAULT 1,
    total_amount numeric(14,2) DEFAULT 0,
    expect_date date,
    remark character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    source_no character varying(32),
    contract_id bigint,
    received_qty integer DEFAULT 0 NOT NULL
);


--
-- Name: TABLE pur_order; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.pur_order IS '采购单';


--
-- Name: COLUMN pur_order.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_order.status IS '1 草稿 2 待审核 3 已审核 4 已入库 5 已取消';


--
-- Name: COLUMN pur_order.received_qty; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_order.received_qty IS '已收数量（表头汇总，= SUM(pur_order_item.received_qty)；行级明细为唯一台账）';


--
-- Name: COLUMN pur_order.total_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_order.total_amount IS '采购总额 = sum(明细 amount)，后端计算';


--
-- Name: COLUMN pur_order.source_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_order.source_no IS '来源单据号（要货单号），手工新建的采购单为空';


--
-- Name: COLUMN pur_order.contract_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_order.contract_id IS '关联采购合同编号，空表示未挂合同';


--
-- Name: pur_order_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pur_order_item (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    order_id bigint NOT NULL,
    product_id bigint NOT NULL,
    quantity integer DEFAULT 1 NOT NULL,
    price numeric(14,2) DEFAULT 0 NOT NULL,
    amount numeric(14,2) DEFAULT 0 NOT NULL,
    received_qty integer DEFAULT 0,
    remark character varying(256),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    batch_no character varying(64)
);


--
-- Name: TABLE pur_order_item; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.pur_order_item IS '采购单明细';


--
-- Name: COLUMN pur_order_item.price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_order_item.price IS '采购单价';


--
-- Name: COLUMN pur_order_item.amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_order_item.amount IS '金额 = quantity * price';


--
-- Name: COLUMN pur_order_item.received_qty; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_order_item.received_qty IS '已收货数量，由库存模块回写';


--
-- Name: COLUMN pur_order_item.batch_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_order_item.batch_no IS '批次号；产品启用批次管理时必填，入库时写入 stock_batch';


--
-- Name: pur_requisition; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pur_requisition (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    req_no character varying(32) NOT NULL,
    project_id bigint,
    project_name character varying(128),
    supplier_id bigint,
    require_date date,
    applicant_id bigint,
    status smallint DEFAULT 1 NOT NULL,
    approver_id bigint,
    approve_time timestamp without time zone,
    approve_opinion character varying(255),
    converted_order_no character varying(32),
    converted_time timestamp without time zone,
    remark character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE pur_requisition; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.pur_requisition IS '要货单（项目现场提料申请）';


--
-- Name: COLUMN pur_requisition.req_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_requisition.req_no IS '要货单号：YL + yyyyMMdd + 4 位当日序号';


--
-- Name: COLUMN pur_requisition.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_requisition.status IS '1 草稿 2 待审批 3 已通过 4 已驳回 5 已转采购';


--
-- Name: COLUMN pur_requisition.converted_order_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_requisition.converted_order_no IS '转单后生成的采购单号';


--
-- Name: pur_requisition_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pur_requisition_item (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    req_id bigint NOT NULL,
    product_id bigint NOT NULL,
    quantity integer DEFAULT 1 NOT NULL,
    expect_price numeric(14,2) DEFAULT 0 NOT NULL,
    amount numeric(14,2) DEFAULT 0 NOT NULL,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE pur_requisition_item; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.pur_requisition_item IS '要货单明细';


--
-- Name: COLUMN pur_requisition_item.expect_price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_requisition_item.expect_price IS '期望单价，转采购单时作为采购单价初值';


--
-- Name: pur_stock_prep; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pur_stock_prep (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    prep_no character varying(32) NOT NULL,
    warehouse_id bigint NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    applicant_id bigint,
    instock_time timestamp without time zone,
    remark character varying(512),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE pur_stock_prep; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.pur_stock_prep IS '备货单';


--
-- Name: COLUMN pur_stock_prep.prep_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_stock_prep.prep_no IS '备货单号：BH + yyyyMMdd + 4 位当日序号';


--
-- Name: COLUMN pur_stock_prep.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_stock_prep.status IS '1 草稿 2 备货中 3 已入库 4 已作废';


--
-- Name: pur_stock_prep_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pur_stock_prep_item (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    prep_id bigint NOT NULL,
    product_id bigint NOT NULL,
    prep_qty integer DEFAULT 1 NOT NULL,
    received_qty integer DEFAULT 0 NOT NULL,
    batch_no character varying(64),
    cost_price numeric(14,2),
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE pur_stock_prep_item; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.pur_stock_prep_item IS '备货单明细';


--
-- Name: COLUMN pur_stock_prep_item.received_qty; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_stock_prep_item.received_qty IS '已入库数量，入库时按 prep_qty - received_qty 的差额写入库存';


--
-- Name: COLUMN pur_stock_prep_item.cost_price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_stock_prep_item.cost_price IS '入库成本价，留空取产品当前成本价';


--
-- Name: pur_supplier; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pur_supplier (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    name character varying(128) NOT NULL,
    address character varying(256),
    contact_name character varying(64),
    contact_phone character varying(32),
    bank_account character varying(64),
    tax_no character varying(64),
    remark character varying(512),
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE pur_supplier; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.pur_supplier IS '采购供应商';


--
-- Name: COLUMN pur_supplier.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.pur_supplier.status IS '0 合作中 1 已停用';


--
-- Name: screen_share_token; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.screen_share_token (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    token character varying(64) NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    remark character varying(255) DEFAULT ''::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: screen_widget_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.screen_widget_config (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    widget_key character varying(64) NOT NULL,
    widget_type character varying(16) NOT NULL,
    label character varying(64) NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    remark character varying(255),
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64),
    deleted smallint DEFAULT 0 NOT NULL,
    config_json character varying(512)
);


--
-- Name: TABLE screen_widget_config; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.screen_widget_config IS '大屏组件开关：谁显示、什么顺序，后台可改';


--
-- Name: COLUMN screen_widget_config.widget_key; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.screen_widget_config.widget_key IS '稳定标识（energy.power 等），改 label 不影响代码';


--
-- Name: COLUMN screen_widget_config.config_json; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.screen_widget_config.config_json IS '卡片自己的数据参数：{projectId, domains}';


--
-- Name: stock_balance; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_balance (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    warehouse_id bigint NOT NULL,
    product_id bigint NOT NULL,
    batch_no character varying(64),
    quantity integer DEFAULT 0 NOT NULL,
    locked_qty integer DEFAULT 0 NOT NULL,
    cost_price numeric(12,2) DEFAULT 0,
    alarm_qty integer DEFAULT 0,
    prepare_qty integer DEFAULT 0,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: stock_batch; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_batch (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    product_id bigint NOT NULL,
    batch_no character varying(64) NOT NULL,
    produce_date date,
    expire_date date,
    quantity integer DEFAULT 0 NOT NULL,
    cost_price numeric(14,2) DEFAULT 0 NOT NULL,
    supplier_id bigint,
    source_no character varying(64),
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0,
    warehouse_id bigint
);


--
-- Name: TABLE stock_batch; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.stock_batch IS '批次台账（prd_product.enable_batch=true 的产品必填批次号）';


--
-- Name: COLUMN stock_batch.expire_date; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_batch.expire_date IS '有效期，FEFO 排序依据；空表示不限期';


--
-- Name: COLUMN stock_batch.quantity; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_batch.quantity IS '该批次在本仓库的现存总量，应与 stock_balance 同 (仓库, 产品, 批次) 一致';


--
-- Name: COLUMN stock_batch.warehouse_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_batch.warehouse_id IS '所属仓库；历史数据可为空，新入库必须写仓库';


--
-- Name: stock_flow; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_flow (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    warehouse_id bigint NOT NULL,
    product_id bigint NOT NULL,
    biz_type character varying(32) NOT NULL,
    biz_no character varying(64),
    direction smallint NOT NULL,
    quantity integer NOT NULL,
    before_qty integer,
    after_qty integer,
    cost_price numeric(12,2),
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    batch_no character varying(64),
    source_type smallint
);


--
-- Name: COLUMN stock_flow.batch_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_flow.batch_no IS '批次号，与 stock_balance 保持一致；空表示不分批次';


--
-- Name: COLUMN stock_flow.source_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_flow.source_type IS '来源单据类型：1 采购 2 项目 3 调拨 4 盘点 5 其他；空表示手工录入';


--
-- Name: stock_inout_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_inout_type (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    code character varying(32) NOT NULL,
    name character varying(32) NOT NULL,
    direction smallint DEFAULT 1 NOT NULL,
    built_in boolean DEFAULT false NOT NULL,
    sort integer DEFAULT 0,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE stock_inout_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.stock_inout_type IS '出入库类型字典';


--
-- Name: COLUMN stock_inout_type.code; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_inout_type.code IS '类型编码，写入 stock_flow.biz_type，用过不可改';


--
-- Name: COLUMN stock_inout_type.direction; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_inout_type.direction IS '1 入 2 出（仅用于分组展示）';


--
-- Name: COLUMN stock_inout_type.built_in; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_inout_type.built_in IS '系统内置：不可删除，只可停用';


--
-- Name: COLUMN stock_inout_type.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_inout_type.status IS '0 启用 1 停用';


--
-- Name: stock_project_out; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_project_out (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    out_no character varying(32) NOT NULL,
    project_id bigint NOT NULL,
    project_name character varying(128),
    warehouse_id bigint NOT NULL,
    receiver_name character varying(64),
    status smallint DEFAULT 1 NOT NULL,
    out_time timestamp without time zone,
    item_count integer DEFAULT 0 NOT NULL,
    total_qty integer DEFAULT 0 NOT NULL,
    total_cost_amount numeric(14,2) DEFAULT 0 NOT NULL,
    out_operator_id bigint,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE stock_project_out; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.stock_project_out IS '项目出货单（把料发到具体施工项目）';


--
-- Name: COLUMN stock_project_out.out_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_project_out.out_no IS '出货单号：XM + yyyyMMdd + 4 位当日序号';


--
-- Name: COLUMN stock_project_out.receiver_name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_project_out.receiver_name IS '领用人姓名（施工现场人员，不要求是系统用户）';


--
-- Name: COLUMN stock_project_out.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_project_out.status IS '1 草稿 2 待出货 3 已出货';


--
-- Name: COLUMN stock_project_out.total_cost_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_project_out.total_cost_amount IS '出货成本合计（成本价快照 * 数量）';


--
-- Name: stock_project_out_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_project_out_item (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    out_id bigint NOT NULL,
    product_id bigint NOT NULL,
    batch_no character varying(64),
    quantity integer DEFAULT 0 NOT NULL,
    cost_price numeric(12,2) DEFAULT 0 NOT NULL,
    amount numeric(14,2) DEFAULT 0 NOT NULL,
    stage_name character varying(64),
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE stock_project_out_item; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.stock_project_out_item IS '项目出货明细';


--
-- Name: COLUMN stock_project_out_item.cost_price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_project_out_item.cost_price IS '成本价快照：出货瞬间 stock_balance.cost_price，之后不再变';


--
-- Name: COLUMN stock_project_out_item.amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_project_out_item.amount IS '成本金额 = 数量 * 成本价快照';


--
-- Name: COLUMN stock_project_out_item.stage_name; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_project_out_item.stage_name IS '施工阶段，用于按阶段汇总项目成本';


--
-- Name: stock_sale_order; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_sale_order (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    order_no character varying(32) NOT NULL,
    customer_id bigint,
    customer_name character varying(128),
    receive_address character varying(255),
    warehouse_id bigint NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    salesman_id bigint,
    order_time timestamp without time zone,
    out_time timestamp without time zone,
    item_count integer DEFAULT 0 NOT NULL,
    total_qty integer DEFAULT 0 NOT NULL,
    total_amount numeric(14,2) DEFAULT 0 NOT NULL,
    discount_amount numeric(14,2) DEFAULT 0 NOT NULL,
    actual_amount numeric(14,2) DEFAULT 0 NOT NULL,
    out_operator_id bigint,
    cancel_reason character varying(255),
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE stock_sale_order; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.stock_sale_order IS '销售单（卖给终端客户的出库单）';


--
-- Name: COLUMN stock_sale_order.order_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sale_order.order_no IS '销售单号：XS + yyyyMMdd + 4 位当日序号';


--
-- Name: COLUMN stock_sale_order.receive_address; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sale_order.receive_address IS '收货地址（下单时的快照，不跟客户档案联动）';


--
-- Name: COLUMN stock_sale_order.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sale_order.status IS '1 草稿 2 待出库 3 已出库 4 已作废';


--
-- Name: COLUMN stock_sale_order.total_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sale_order.total_amount IS '明细金额合计（赠品行金额为 0）';


--
-- Name: COLUMN stock_sale_order.actual_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sale_order.actual_amount IS '实收金额 = 金额合计 - 优惠金额';


--
-- Name: stock_sale_order_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_sale_order_item (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    order_id bigint NOT NULL,
    product_id bigint NOT NULL,
    batch_no character varying(64),
    quantity integer DEFAULT 0 NOT NULL,
    price numeric(12,2) DEFAULT 0 NOT NULL,
    amount numeric(14,2) DEFAULT 0 NOT NULL,
    gift boolean DEFAULT false NOT NULL,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE stock_sale_order_item; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.stock_sale_order_item IS '销售单明细';


--
-- Name: COLUMN stock_sale_order_item.price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sale_order_item.price IS '成交单价；赠品行记 0';


--
-- Name: COLUMN stock_sale_order_item.amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sale_order_item.amount IS '金额 = 数量 * 单价；赠品行记 0';


--
-- Name: COLUMN stock_sale_order_item.gift; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sale_order_item.gift IS '是否赠品：金额为 0 但仍扣库存';


--
-- Name: stock_sn_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_sn_log (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    product_id bigint NOT NULL,
    sn_code character varying(128) NOT NULL,
    warehouse_id bigint,
    batch_no character varying(64),
    status smallint DEFAULT 1 NOT NULL,
    in_biz_no character varying(64),
    in_time timestamp without time zone,
    out_biz_no character varying(64),
    out_type smallint,
    out_time timestamp without time zone,
    customer_id bigint,
    project_id bigint,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE stock_sn_log; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.stock_sn_log IS 'SN 序列号台账（prd_product.enable_sn 的实现）';


--
-- Name: COLUMN stock_sn_log.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sn_log.status IS '1 在库 2 已出库 3 已退回 4 已报废';


--
-- Name: COLUMN stock_sn_log.in_biz_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sn_log.in_biz_no IS '入库单据号（手工入库 / 采购入库单号）';


--
-- Name: COLUMN stock_sn_log.out_biz_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sn_log.out_biz_no IS '出库单据号（销售单号 XS... / 出货单号 XM...）';


--
-- Name: COLUMN stock_sn_log.out_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_sn_log.out_type IS '出库来源：1 销售单 2 项目出货 3 其他';


--
-- Name: stock_take; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_take (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    take_no character varying(32) NOT NULL,
    warehouse_id bigint NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    item_count integer DEFAULT 0 NOT NULL,
    book_qty_total integer DEFAULT 0 NOT NULL,
    actual_qty_total integer DEFAULT 0 NOT NULL,
    profit_qty_total integer DEFAULT 0 NOT NULL,
    loss_qty_total integer DEFAULT 0 NOT NULL,
    profit_amount numeric(12,2) DEFAULT 0 NOT NULL,
    loss_amount numeric(12,2) DEFAULT 0 NOT NULL,
    operator_id bigint,
    submit_time timestamp without time zone,
    auditor_id bigint,
    audit_time timestamp without time zone,
    audit_remark character varying(255),
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE stock_take; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.stock_take IS '库存盘点单';


--
-- Name: COLUMN stock_take.take_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take.take_no IS '盘点单号：PD + yyyyMMdd + 4 位当日序号';


--
-- Name: COLUMN stock_take.status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take.status IS '1 草稿 2 盘点中 3 待审核 4 已审核 5 已作废';


--
-- Name: COLUMN stock_take.book_qty_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take.book_qty_total IS '账面数量合计（创建时的余额快照，之后不再变）';


--
-- Name: COLUMN stock_take.actual_qty_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take.actual_qty_total IS '实盘数量合计';


--
-- Name: COLUMN stock_take.profit_qty_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take.profit_qty_total IS '盘盈数量合计（正数）';


--
-- Name: COLUMN stock_take.loss_qty_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take.loss_qty_total IS '盘亏数量合计（正数）';


--
-- Name: stock_take_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_take_item (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    take_id bigint NOT NULL,
    warehouse_id bigint NOT NULL,
    product_id bigint NOT NULL,
    batch_no character varying(64),
    book_qty integer DEFAULT 0 NOT NULL,
    actual_qty integer,
    diff_qty integer DEFAULT 0 NOT NULL,
    cost_price numeric(12,2) DEFAULT 0,
    diff_amount numeric(12,2) DEFAULT 0 NOT NULL,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: TABLE stock_take_item; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.stock_take_item IS '库存盘点明细';


--
-- Name: COLUMN stock_take_item.book_qty; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take_item.book_qty IS '账面数量（创建盘点单时的余额快照）';


--
-- Name: COLUMN stock_take_item.actual_qty; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take_item.actual_qty IS '实盘数量，NULL 表示尚未录入';


--
-- Name: COLUMN stock_take_item.diff_qty; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take_item.diff_qty IS '差异数量 = 实盘 - 账面；正数盘盈、负数盘亏';


--
-- Name: COLUMN stock_take_item.diff_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.stock_take_item.diff_amount IS '差异金额 = 差异数量 * 快照成本价';


--
-- Name: stock_warehouse; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stock_warehouse (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    name character varying(64) NOT NULL,
    address character varying(255),
    manager_id bigint,
    is_default boolean DEFAULT false NOT NULL,
    status smallint DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0
);


--
-- Name: workbench_widget_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.workbench_widget_config (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 1 NOT NULL,
    widget_key character varying(64) NOT NULL,
    widget_type character varying(16) NOT NULL,
    label character varying(64) NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    remark character varying(255),
    creator character varying(64),
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64),
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE workbench_widget_config; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.workbench_widget_config IS '首页工作台卡片开关：显示哪些、什么顺序，后台可改';


--
-- Name: COLUMN workbench_widget_config.widget_key; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.workbench_widget_config.widget_key IS '稳定标识（kpi.month.sign 等），改 label 不影响代码';


--
-- Name: COLUMN workbench_widget_config.widget_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.workbench_widget_config.widget_type IS 'kpi / chart / panel / table';


--
-- Name: agent_api_key agent_api_key_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.agent_api_key
    ADD CONSTRAINT agent_api_key_pkey PRIMARY KEY (id);


--
-- Name: agent_approval_task agent_approval_task_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.agent_approval_task
    ADD CONSTRAINT agent_approval_task_pkey PRIMARY KEY (id);


--
-- Name: agent_audit agent_audit_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.agent_audit
    ADD CONSTRAINT agent_audit_pkey PRIMARY KEY (id);


--
-- Name: agent_level agent_level_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.agent_level
    ADD CONSTRAINT agent_level_pkey PRIMARY KEY (id);


--
-- Name: agent_llm_config agent_llm_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.agent_llm_config
    ADD CONSTRAINT agent_llm_config_pkey PRIMARY KEY (id);


--
-- Name: agent_policy agent_policy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.agent_policy
    ADD CONSTRAINT agent_policy_pkey PRIMARY KEY (id);


--
-- Name: agent_tool agent_tool_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.agent_tool
    ADD CONSTRAINT agent_tool_pkey PRIMARY KEY (id);


--
-- Name: biz_acceptance biz_acceptance_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biz_acceptance
    ADD CONSTRAINT biz_acceptance_pkey PRIMARY KEY (id);


--
-- Name: biz_dispatch_order biz_dispatch_order_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biz_dispatch_order
    ADD CONSTRAINT biz_dispatch_order_pkey PRIMARY KEY (id);


--
-- Name: biz_inspection_issue biz_inspection_issue_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biz_inspection_issue
    ADD CONSTRAINT biz_inspection_issue_pkey PRIMARY KEY (id);


--
-- Name: biz_inspection biz_inspection_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biz_inspection
    ADD CONSTRAINT biz_inspection_pkey PRIMARY KEY (id);


--
-- Name: biz_verify_batch biz_verify_batch_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biz_verify_batch
    ADD CONSTRAINT biz_verify_batch_pkey PRIMARY KEY (id);


--
-- Name: biz_verify_code biz_verify_code_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biz_verify_code
    ADD CONSTRAINT biz_verify_code_pkey PRIMARY KEY (id);


--
-- Name: biz_wanshifu_callback_log biz_wanshifu_callback_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biz_wanshifu_callback_log
    ADD CONSTRAINT biz_wanshifu_callback_log_pkey PRIMARY KEY (id);


--
-- Name: brand_asset brand_asset_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.brand_asset
    ADD CONSTRAINT brand_asset_pkey PRIMARY KEY (id);


--
-- Name: brand_config brand_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.brand_config
    ADD CONSTRAINT brand_config_pkey PRIMARY KEY (id);


--
-- Name: brand_kb_config brand_kb_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.brand_kb_config
    ADD CONSTRAINT brand_kb_config_pkey PRIMARY KEY (id);


--
-- Name: brand_theme brand_theme_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.brand_theme
    ADD CONSTRAINT brand_theme_pkey PRIMARY KEY (id);


--
-- Name: crm_aftersale_log crm_aftersale_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_aftersale_log
    ADD CONSTRAINT crm_aftersale_log_pkey PRIMARY KEY (id);


--
-- Name: crm_aftersale crm_aftersale_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_aftersale
    ADD CONSTRAINT crm_aftersale_pkey PRIMARY KEY (id);


--
-- Name: crm_aftersale_solution crm_aftersale_solution_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_aftersale_solution
    ADD CONSTRAINT crm_aftersale_solution_pkey PRIMARY KEY (id);


--
-- Name: crm_aftersale_type crm_aftersale_type_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_aftersale_type
    ADD CONSTRAINT crm_aftersale_type_pkey PRIMARY KEY (id);


--
-- Name: crm_agent_chat_message crm_agent_chat_message_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_agent_chat_message
    ADD CONSTRAINT crm_agent_chat_message_pkey PRIMARY KEY (id);


--
-- Name: crm_agent_chat_session crm_agent_chat_session_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_agent_chat_session
    ADD CONSTRAINT crm_agent_chat_session_pkey PRIMARY KEY (id);


--
-- Name: crm_appointment crm_appointment_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_appointment
    ADD CONSTRAINT crm_appointment_pkey PRIMARY KEY (id);


--
-- Name: crm_channel crm_channel_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_channel
    ADD CONSTRAINT crm_channel_pkey PRIMARY KEY (id);


--
-- Name: crm_customer_field_value crm_customer_field_value_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_customer_field_value
    ADD CONSTRAINT crm_customer_field_value_pkey PRIMARY KEY (id);


--
-- Name: crm_customer crm_customer_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_customer
    ADD CONSTRAINT crm_customer_pkey PRIMARY KEY (id);


--
-- Name: crm_field_def crm_field_def_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_field_def
    ADD CONSTRAINT crm_field_def_pkey PRIMARY KEY (id);


--
-- Name: crm_search_field crm_search_field_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_search_field
    ADD CONSTRAINT crm_search_field_pkey PRIMARY KEY (id);


--
-- Name: crm_setting_dict crm_setting_dict_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.crm_setting_dict
    ADD CONSTRAINT crm_setting_dict_pkey PRIMARY KEY (id);


--
-- Name: doc_page_image doc_page_image_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.doc_page_image
    ADD CONSTRAINT doc_page_image_pkey PRIMARY KEY (id);


--
-- Name: edu_attendance edu_attendance_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_attendance
    ADD CONSTRAINT edu_attendance_pkey PRIMARY KEY (id);


--
-- Name: edu_class edu_class_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_class
    ADD CONSTRAINT edu_class_pkey PRIMARY KEY (id);


--
-- Name: edu_course edu_course_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_course
    ADD CONSTRAINT edu_course_pkey PRIMARY KEY (id);


--
-- Name: edu_enrollment edu_enrollment_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_enrollment
    ADD CONSTRAINT edu_enrollment_pkey PRIMARY KEY (id);


--
-- Name: edu_schedule edu_schedule_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_schedule
    ADD CONSTRAINT edu_schedule_pkey PRIMARY KEY (id);


--
-- Name: edu_score_record edu_score_record_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_score_record
    ADD CONSTRAINT edu_score_record_pkey PRIMARY KEY (id);


--
-- Name: edu_scoring_draw edu_scoring_draw_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_scoring_draw
    ADD CONSTRAINT edu_scoring_draw_pkey PRIMARY KEY (id);


--
-- Name: edu_scoring_event edu_scoring_event_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_scoring_event
    ADD CONSTRAINT edu_scoring_event_pkey PRIMARY KEY (id);


--
-- Name: edu_scoring_result edu_scoring_result_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_scoring_result
    ADD CONSTRAINT edu_scoring_result_pkey PRIMARY KEY (id);


--
-- Name: edu_scoring_session edu_scoring_session_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_scoring_session
    ADD CONSTRAINT edu_scoring_session_pkey PRIMARY KEY (id);


--
-- Name: edu_student edu_student_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_student
    ADD CONSTRAINT edu_student_pkey PRIMARY KEY (id);


--
-- Name: edu_teacher edu_teacher_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.edu_teacher
    ADD CONSTRAINT edu_teacher_pkey PRIMARY KEY (id);


--
-- Name: ele_contract ele_contract_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ele_contract
    ADD CONSTRAINT ele_contract_pkey PRIMARY KEY (id);


--
-- Name: ele_contract_template ele_contract_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ele_contract_template
    ADD CONSTRAINT ele_contract_template_pkey PRIMARY KEY (id);


--
-- Name: ele_seal ele_seal_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ele_seal
    ADD CONSTRAINT ele_seal_pkey PRIMARY KEY (id);


--
-- Name: fin_balance fin_balance_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fin_balance
    ADD CONSTRAINT fin_balance_pkey PRIMARY KEY (id);


--
-- Name: fin_flow fin_flow_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fin_flow
    ADD CONSTRAINT fin_flow_pkey PRIMARY KEY (id);


--
-- Name: fin_settlement_method fin_settlement_method_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fin_settlement_method
    ADD CONSTRAINT fin_settlement_method_pkey PRIMARY KEY (id);


--
-- Name: fin_subject fin_subject_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fin_subject
    ADD CONSTRAINT fin_subject_pkey PRIMARY KEY (id);


--
-- Name: fin_voucher fin_voucher_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fin_voucher
    ADD CONSTRAINT fin_voucher_pkey PRIMARY KEY (id);


--
-- Name: fms_account_set fms_account_set_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_account_set
    ADD CONSTRAINT fms_account_set_pkey PRIMARY KEY (id);


--
-- Name: fms_account_user fms_account_user_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_account_user
    ADD CONSTRAINT fms_account_user_pkey PRIMARY KEY (id);


--
-- Name: fms_assist_combination fms_assist_combination_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_assist_combination
    ADD CONSTRAINT fms_assist_combination_pkey PRIMARY KEY (id);


--
-- Name: fms_auxiliary_item fms_auxiliary_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_auxiliary_item
    ADD CONSTRAINT fms_auxiliary_item_pkey PRIMARY KEY (id);


--
-- Name: fms_auxiliary_type fms_auxiliary_type_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_auxiliary_type
    ADD CONSTRAINT fms_auxiliary_type_pkey PRIMARY KEY (id);


--
-- Name: fms_balance_sheet_config fms_balance_sheet_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_balance_sheet_config
    ADD CONSTRAINT fms_balance_sheet_config_pkey PRIMARY KEY (id);


--
-- Name: fms_balance_sheet_report fms_balance_sheet_report_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_balance_sheet_report
    ADD CONSTRAINT fms_balance_sheet_report_pkey PRIMARY KEY (id);


--
-- Name: fms_cash_flow_extend_config fms_cash_flow_extend_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_cash_flow_extend_config
    ADD CONSTRAINT fms_cash_flow_extend_config_pkey PRIMARY KEY (id);


--
-- Name: fms_cash_flow_extend_data fms_cash_flow_extend_data_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_cash_flow_extend_data
    ADD CONSTRAINT fms_cash_flow_extend_data_pkey PRIMARY KEY (id);


--
-- Name: fms_cash_flow_statement_config fms_cash_flow_statement_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_cash_flow_statement_config
    ADD CONSTRAINT fms_cash_flow_statement_config_pkey PRIMARY KEY (id);


--
-- Name: fms_cash_flow_statement_report fms_cash_flow_statement_report_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_cash_flow_statement_report
    ADD CONSTRAINT fms_cash_flow_statement_report_pkey PRIMARY KEY (id);


--
-- Name: fms_closing_period fms_closing_period_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_closing_period
    ADD CONSTRAINT fms_closing_period_pkey PRIMARY KEY (id);


--
-- Name: fms_closing fms_closing_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_closing
    ADD CONSTRAINT fms_closing_pkey PRIMARY KEY (id);


--
-- Name: fms_closing_template fms_closing_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_closing_template
    ADD CONSTRAINT fms_closing_template_pkey PRIMARY KEY (id);


--
-- Name: fms_closing_voucher fms_closing_voucher_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_closing_voucher
    ADD CONSTRAINT fms_closing_voucher_pkey PRIMARY KEY (id);


--
-- Name: fms_currency fms_currency_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_currency
    ADD CONSTRAINT fms_currency_pkey PRIMARY KEY (id);


--
-- Name: fms_digest fms_digest_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_digest
    ADD CONSTRAINT fms_digest_pkey PRIMARY KEY (id);


--
-- Name: fms_finance_indicator fms_finance_indicator_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_finance_indicator
    ADD CONSTRAINT fms_finance_indicator_pkey PRIMARY KEY (id);


--
-- Name: fms_finance_parameter fms_finance_parameter_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_finance_parameter
    ADD CONSTRAINT fms_finance_parameter_pkey PRIMARY KEY (id);


--
-- Name: fms_income_statement_config fms_income_statement_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_income_statement_config
    ADD CONSTRAINT fms_income_statement_config_pkey PRIMARY KEY (id);


--
-- Name: fms_income_statement_report fms_income_statement_report_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_income_statement_report
    ADD CONSTRAINT fms_income_statement_report_pkey PRIMARY KEY (id);


--
-- Name: fms_initial_balance fms_initial_balance_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_initial_balance
    ADD CONSTRAINT fms_initial_balance_pkey PRIMARY KEY (id);


--
-- Name: fms_report_template fms_report_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_report_template
    ADD CONSTRAINT fms_report_template_pkey PRIMARY KEY (id);


--
-- Name: fms_subject fms_subject_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_subject
    ADD CONSTRAINT fms_subject_pkey PRIMARY KEY (id);


--
-- Name: fms_subject_template fms_subject_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_subject_template
    ADD CONSTRAINT fms_subject_template_pkey PRIMARY KEY (id);


--
-- Name: fms_voucher_entry fms_voucher_entry_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_voucher_entry
    ADD CONSTRAINT fms_voucher_entry_pkey PRIMARY KEY (id);


--
-- Name: fms_voucher fms_voucher_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_voucher
    ADD CONSTRAINT fms_voucher_pkey PRIMARY KEY (id);


--
-- Name: fms_voucher_template_category fms_voucher_template_category_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_voucher_template_category
    ADD CONSTRAINT fms_voucher_template_category_pkey PRIMARY KEY (id);


--
-- Name: fms_voucher_template fms_voucher_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_voucher_template
    ADD CONSTRAINT fms_voucher_template_pkey PRIMARY KEY (id);


--
-- Name: fms_voucher_word fms_voucher_word_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fms_voucher_word
    ADD CONSTRAINT fms_voucher_word_pkey PRIMARY KEY (id);


--
-- Name: iot_alert_event iot_alert_event_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_alert_event
    ADD CONSTRAINT iot_alert_event_pkey PRIMARY KEY (id);


--
-- Name: iot_alert_rule iot_alert_rule_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_alert_rule
    ADD CONSTRAINT iot_alert_rule_pkey PRIMARY KEY (id);


--
-- Name: iot_device iot_device_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_device
    ADD CONSTRAINT iot_device_pkey PRIMARY KEY (id);


--
-- Name: iot_dispatch iot_dispatch_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_dispatch
    ADD CONSTRAINT iot_dispatch_pkey PRIMARY KEY (id);


--
-- Name: iot_frp_server iot_frp_server_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_frp_server
    ADD CONSTRAINT iot_frp_server_pkey PRIMARY KEY (id);


--
-- Name: iot_ha_instance iot_ha_instance_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_ha_instance
    ADD CONSTRAINT iot_ha_instance_pkey PRIMARY KEY (id);


--
-- Name: iot_hall_config iot_hall_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_hall_config
    ADD CONSTRAINT iot_hall_config_pkey PRIMARY KEY (id);


--
-- Name: iot_instance_grant iot_instance_grant_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_instance_grant
    ADD CONSTRAINT iot_instance_grant_pkey PRIMARY KEY (id);


--
-- Name: iot_scene iot_scene_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_scene
    ADD CONSTRAINT iot_scene_pkey PRIMARY KEY (id);


--
-- Name: iot_scene_template iot_scene_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_scene_template
    ADD CONSTRAINT iot_scene_template_pkey PRIMARY KEY (id);


--
-- Name: iot_space iot_space_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.iot_space
    ADD CONSTRAINT iot_space_pkey PRIMARY KEY (id);


--
-- Name: kb_chunk kb_chunk_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.kb_chunk
    ADD CONSTRAINT kb_chunk_pkey PRIMARY KEY (id);


--
-- Name: kb_document kb_document_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.kb_document
    ADD CONSTRAINT kb_document_pkey PRIMARY KEY (id);


--
-- Name: kb_embedding_config kb_embedding_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.kb_embedding_config
    ADD CONSTRAINT kb_embedding_config_pkey PRIMARY KEY (id);


--
-- Name: mkt_game_activity mkt_game_activity_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mkt_game_activity
    ADD CONSTRAINT mkt_game_activity_pkey PRIMARY KEY (id);


--
-- Name: mkt_game_draw mkt_game_draw_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mkt_game_draw
    ADD CONSTRAINT mkt_game_draw_pkey PRIMARY KEY (id);


--
-- Name: mkt_game_prize mkt_game_prize_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mkt_game_prize
    ADD CONSTRAINT mkt_game_prize_pkey PRIMARY KEY (id);


--
-- Name: mkt_game_sign mkt_game_sign_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mkt_game_sign
    ADD CONSTRAINT mkt_game_sign_pkey PRIMARY KEY (id);


--
-- Name: mkt_game_user mkt_game_user_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mkt_game_user
    ADD CONSTRAINT mkt_game_user_pkey PRIMARY KEY (id);


--
-- Name: prd_product_3d_model pk_prd_product_3d_model; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_product_3d_model
    ADD CONSTRAINT pk_prd_product_3d_model PRIMARY KEY (id);


--
-- Name: plan_config plan_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_config
    ADD CONSTRAINT plan_config_pkey PRIMARY KEY (id);


--
-- Name: plan_doc plan_doc_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_doc
    ADD CONSTRAINT plan_doc_pkey PRIMARY KEY (id);


--
-- Name: plan_floorplan plan_floorplan_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_floorplan
    ADD CONSTRAINT plan_floorplan_pkey PRIMARY KEY (id);


--
-- Name: plan_floorplan_variant plan_floorplan_variant_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_floorplan_variant
    ADD CONSTRAINT plan_floorplan_variant_pkey PRIMARY KEY (id);


--
-- Name: plan_item plan_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_item
    ADD CONSTRAINT plan_item_pkey PRIMARY KEY (id);


--
-- Name: plan_main plan_main_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_main
    ADD CONSTRAINT plan_main_pkey PRIMARY KEY (id);


--
-- Name: plan_material plan_material_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_material
    ADD CONSTRAINT plan_material_pkey PRIMARY KEY (id);


--
-- Name: plan_opening plan_opening_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_opening
    ADD CONSTRAINT plan_opening_pkey PRIMARY KEY (id);


--
-- Name: plan_quote_item plan_quote_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_quote_item
    ADD CONSTRAINT plan_quote_item_pkey PRIMARY KEY (id);


--
-- Name: plan_quote plan_quote_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_quote
    ADD CONSTRAINT plan_quote_pkey PRIMARY KEY (id);


--
-- Name: plan_room plan_room_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_room
    ADD CONSTRAINT plan_room_pkey PRIMARY KEY (id);


--
-- Name: plan_share plan_share_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_share
    ADD CONSTRAINT plan_share_pkey PRIMARY KEY (id);


--
-- Name: plan_template_item plan_template_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_template_item
    ADD CONSTRAINT plan_template_item_pkey PRIMARY KEY (id);


--
-- Name: plan_wall plan_wall_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.plan_wall
    ADD CONSTRAINT plan_wall_pkey PRIMARY KEY (id);


--
-- Name: prd_brand prd_brand_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_brand
    ADD CONSTRAINT prd_brand_pkey PRIMARY KEY (id);


--
-- Name: prd_category prd_category_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_category
    ADD CONSTRAINT prd_category_pkey PRIMARY KEY (id);


--
-- Name: prd_customer_product prd_customer_product_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_customer_product
    ADD CONSTRAINT prd_customer_product_pkey PRIMARY KEY (id);


--
-- Name: prd_image_group prd_image_group_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_image_group
    ADD CONSTRAINT prd_image_group_pkey PRIMARY KEY (id);


--
-- Name: prd_material prd_material_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_material
    ADD CONSTRAINT prd_material_pkey PRIMARY KEY (id);


--
-- Name: prd_point_icon prd_point_icon_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_point_icon
    ADD CONSTRAINT prd_point_icon_pkey PRIMARY KEY (id);


--
-- Name: prd_price_level prd_price_level_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_price_level
    ADD CONSTRAINT prd_price_level_pkey PRIMARY KEY (id);


--
-- Name: prd_price_level_price prd_price_level_price_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_price_level_price
    ADD CONSTRAINT prd_price_level_price_pkey PRIMARY KEY (id);


--
-- Name: prd_product_image prd_product_image_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_product_image
    ADD CONSTRAINT prd_product_image_pkey PRIMARY KEY (id);


--
-- Name: prd_product prd_product_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prd_product
    ADD CONSTRAINT prd_product_pkey PRIMARY KEY (id);


--
-- Name: prj_project prj_project_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prj_project
    ADD CONSTRAINT prj_project_pkey PRIMARY KEY (id);


--
-- Name: prj_task prj_task_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prj_task
    ADD CONSTRAINT prj_task_pkey PRIMARY KEY (id);


--
-- Name: prj_template prj_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prj_template
    ADD CONSTRAINT prj_template_pkey PRIMARY KEY (id);


--
-- Name: pur_approval_log pur_approval_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pur_approval_log
    ADD CONSTRAINT pur_approval_log_pkey PRIMARY KEY (id);


--
-- Name: pur_contract pur_contract_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pur_contract
    ADD CONSTRAINT pur_contract_pkey PRIMARY KEY (id);


--
-- Name: pur_order_item pur_order_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pur_order_item
    ADD CONSTRAINT pur_order_item_pkey PRIMARY KEY (id);


--
-- Name: pur_order pur_order_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pur_order
    ADD CONSTRAINT pur_order_pkey PRIMARY KEY (id);


--
-- Name: pur_requisition_item pur_requisition_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pur_requisition_item
    ADD CONSTRAINT pur_requisition_item_pkey PRIMARY KEY (id);


--
-- Name: pur_requisition pur_requisition_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pur_requisition
    ADD CONSTRAINT pur_requisition_pkey PRIMARY KEY (id);


--
-- Name: pur_stock_prep_item pur_stock_prep_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pur_stock_prep_item
    ADD CONSTRAINT pur_stock_prep_item_pkey PRIMARY KEY (id);


--
-- Name: pur_stock_prep pur_stock_prep_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pur_stock_prep
    ADD CONSTRAINT pur_stock_prep_pkey PRIMARY KEY (id);


--
-- Name: pur_supplier pur_supplier_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pur_supplier
    ADD CONSTRAINT pur_supplier_pkey PRIMARY KEY (id);


--
-- Name: screen_share_token screen_share_token_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.screen_share_token
    ADD CONSTRAINT screen_share_token_pkey PRIMARY KEY (id);


--
-- Name: screen_widget_config screen_widget_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.screen_widget_config
    ADD CONSTRAINT screen_widget_config_pkey PRIMARY KEY (id);


--
-- Name: stock_balance stock_balance_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_balance
    ADD CONSTRAINT stock_balance_pkey PRIMARY KEY (id);


--
-- Name: stock_batch stock_batch_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_batch
    ADD CONSTRAINT stock_batch_pkey PRIMARY KEY (id);


--
-- Name: stock_flow stock_flow_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_flow
    ADD CONSTRAINT stock_flow_pkey PRIMARY KEY (id);


--
-- Name: stock_inout_type stock_inout_type_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_inout_type
    ADD CONSTRAINT stock_inout_type_pkey PRIMARY KEY (id);


--
-- Name: stock_project_out_item stock_project_out_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_project_out_item
    ADD CONSTRAINT stock_project_out_item_pkey PRIMARY KEY (id);


--
-- Name: stock_project_out stock_project_out_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_project_out
    ADD CONSTRAINT stock_project_out_pkey PRIMARY KEY (id);


--
-- Name: stock_sale_order_item stock_sale_order_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_sale_order_item
    ADD CONSTRAINT stock_sale_order_item_pkey PRIMARY KEY (id);


--
-- Name: stock_sale_order stock_sale_order_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_sale_order
    ADD CONSTRAINT stock_sale_order_pkey PRIMARY KEY (id);


--
-- Name: stock_sn_log stock_sn_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_sn_log
    ADD CONSTRAINT stock_sn_log_pkey PRIMARY KEY (id);


--
-- Name: stock_take_item stock_take_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_take_item
    ADD CONSTRAINT stock_take_item_pkey PRIMARY KEY (id);


--
-- Name: stock_take stock_take_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_take
    ADD CONSTRAINT stock_take_pkey PRIMARY KEY (id);


--
-- Name: stock_warehouse stock_warehouse_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stock_warehouse
    ADD CONSTRAINT stock_warehouse_pkey PRIMARY KEY (id);


--
-- Name: workbench_widget_config workbench_widget_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workbench_widget_config
    ADD CONSTRAINT workbench_widget_config_pkey PRIMARY KEY (id);


--
-- Name: idx_3dm_category_lod; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_3dm_category_lod ON public.prd_product_3d_model USING btree (category_id, lod, status) WHERE (deleted = 0);


--
-- Name: idx_3dm_product_lod; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_3dm_product_lod ON public.prd_product_3d_model USING btree (product_id, lod, status) WHERE (deleted = 0);


--
-- Name: idx_agent_approval; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_agent_approval ON public.agent_approval_task USING btree (tenant_id, status, create_time DESC);


--
-- Name: idx_agent_audit_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_agent_audit_time ON public.agent_audit USING btree (tenant_id, create_time DESC);


--
-- Name: idx_agent_audit_tool; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_agent_audit_tool ON public.agent_audit USING btree (tenant_id, tool_name, create_time DESC);


--
-- Name: idx_agent_chat_msg_session; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_agent_chat_msg_session ON public.crm_agent_chat_message USING btree (tenant_id, session_id, create_time);


--
-- Name: idx_agent_chat_msg_user_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_agent_chat_msg_user_time ON public.crm_agent_chat_message USING btree (tenant_id, user_id, source, create_time);


--
-- Name: idx_agent_chat_session_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_agent_chat_session_user ON public.crm_agent_chat_session USING btree (tenant_id, user_id, source, last_time DESC);


--
-- Name: idx_agent_key_robot; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_agent_key_robot ON public.agent_api_key USING btree (robot_user_id, status);


--
-- Name: idx_agent_level_level; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_agent_level_level ON public.agent_level USING btree (level);


--
-- Name: idx_agent_level_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_agent_level_tenant_id ON public.agent_level USING btree (tenant_id);


--
-- Name: idx_biz_acceptance_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_biz_acceptance_query ON public.biz_acceptance USING btree (tenant_id, project_id, status, deleted);


--
-- Name: idx_biz_dispatch_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_biz_dispatch_query ON public.biz_dispatch_order USING btree (tenant_id, project_id, status, deleted);


--
-- Name: idx_biz_dispatch_worker; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_biz_dispatch_worker ON public.biz_dispatch_order USING btree (tenant_id, worker_user_id, status, deleted);


--
-- Name: idx_biz_inspection_issue_inspection; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_biz_inspection_issue_inspection ON public.biz_inspection_issue USING btree (tenant_id, inspection_id, deleted);


--
-- Name: idx_biz_inspection_issue_open; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_biz_inspection_issue_open ON public.biz_inspection_issue USING btree (tenant_id, project_id, status, deleted);


--
-- Name: idx_biz_inspection_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_biz_inspection_query ON public.biz_inspection USING btree (tenant_id, project_id, status, deleted);


--
-- Name: idx_biz_inspection_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_biz_inspection_time ON public.biz_inspection USING btree (tenant_id, type, inspect_time, deleted);


--
-- Name: idx_biz_verify_batch_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_biz_verify_batch_type ON public.biz_verify_batch USING btree (tenant_id, biz_type);


--
-- Name: idx_biz_verify_code_batch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_biz_verify_code_batch ON public.biz_verify_code USING btree (batch_id, status);


--
-- Name: idx_brand_asset; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_brand_asset ON public.brand_asset USING btree (tenant_id, asset_type, is_current);


--
-- Name: idx_brand_kb_config_brand; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_brand_kb_config_brand ON public.brand_kb_config USING btree (tenant_id, brand_id) WHERE (deleted = 0);


--
-- Name: idx_crm_aftersale_assign; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_aftersale_assign ON public.crm_aftersale USING btree (tenant_id, assign_user_id, status, deleted);


--
-- Name: idx_crm_aftersale_create; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_aftersale_create ON public.crm_aftersale USING btree (tenant_id, create_time, deleted);


--
-- Name: idx_crm_aftersale_customer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_aftersale_customer ON public.crm_aftersale USING btree (tenant_id, customer_id, create_time);


--
-- Name: idx_crm_aftersale_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_aftersale_dept ON public.crm_aftersale USING btree (tenant_id, dept_id, status, create_time);


--
-- Name: idx_crm_aftersale_log_ticket; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_aftersale_log_ticket ON public.crm_aftersale_log USING btree (tenant_id, ticket_id, id);


--
-- Name: idx_crm_aftersale_solution_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_aftersale_solution_query ON public.crm_aftersale_solution USING btree (tenant_id, status, deleted, sort);


--
-- Name: idx_crm_aftersale_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_aftersale_status ON public.crm_aftersale USING btree (tenant_id, status, deleted);


--
-- Name: idx_crm_aftersale_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_aftersale_type ON public.crm_aftersale USING btree (tenant_id, type_id, deleted);


--
-- Name: idx_crm_aftersale_type_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_aftersale_type_query ON public.crm_aftersale_type USING btree (tenant_id, status, deleted, sort);


--
-- Name: idx_crm_appointment_customer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_appointment_customer ON public.crm_appointment USING btree (tenant_id, customer_id, deleted);


--
-- Name: idx_crm_appointment_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_appointment_status ON public.crm_appointment USING btree (tenant_id, status, appoint_time, deleted);


--
-- Name: idx_crm_appointment_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_appointment_time ON public.crm_appointment USING btree (tenant_id, store_id, appoint_time, deleted);


--
-- Name: idx_crm_cfv_customer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_cfv_customer ON public.crm_customer_field_value USING btree (customer_id);


--
-- Name: idx_crm_cfv_tenant_key; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_cfv_tenant_key ON public.crm_customer_field_value USING btree (tenant_id, field_key) WHERE (deleted = 0);


--
-- Name: idx_crm_channel_sort; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_channel_sort ON public.crm_channel USING btree (tenant_id, deleted, sort);


--
-- Name: idx_crm_customer_channel; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_customer_channel ON public.crm_customer USING btree (tenant_id, channel_id, deleted);


--
-- Name: idx_crm_customer_owner; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_customer_owner ON public.crm_customer USING btree (tenant_id, owner_id, deleted);


--
-- Name: idx_crm_customer_owner_pool; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_customer_owner_pool ON public.crm_customer USING btree (owner_id, pool_status) WHERE (deleted = 0);


--
-- Name: idx_crm_customer_phone; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_customer_phone ON public.crm_customer USING btree (tenant_id, phone);


--
-- Name: idx_crm_customer_pool; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_customer_pool ON public.crm_customer USING btree (pool_status, tenant_id) WHERE (deleted = 0);


--
-- Name: idx_crm_customer_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_customer_query ON public.crm_customer USING btree (tenant_id, dept_id, status, deleted);


--
-- Name: idx_crm_customer_release; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_customer_release ON public.crm_customer USING btree (pool_status, release_time) WHERE (deleted = 0);


--
-- Name: idx_crm_field_def_list; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_field_def_list ON public.crm_field_def USING btree (tenant_id, status, sort) WHERE (deleted = 0);


--
-- Name: idx_crm_search_field_sort; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_search_field_sort ON public.crm_search_field USING btree (tenant_id, deleted, sort);


--
-- Name: idx_crm_setting_dict_key; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_crm_setting_dict_key ON public.crm_setting_dict USING btree (tenant_id, dict_key, deleted, sort);


--
-- Name: idx_dispatch_missing_service_addr; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dispatch_missing_service_addr ON public.biz_dispatch_order USING btree (tenant_id) WHERE ((deleted = 0) AND ((service_province IS NULL) OR (service_city IS NULL)));


--
-- Name: idx_dispatch_source; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dispatch_source ON public.biz_dispatch_order USING btree (tenant_id, source) WHERE (deleted = 0);


--
-- Name: idx_dispatch_third_order_no; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dispatch_third_order_no ON public.biz_dispatch_order USING btree (third_order_no) WHERE (third_order_no IS NOT NULL);


--
-- Name: idx_edu_class_course; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_class_course ON public.edu_class USING btree (course_id);


--
-- Name: idx_edu_class_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_class_tenant ON public.edu_class USING btree (tenant_id, status);


--
-- Name: idx_edu_course_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_course_tenant ON public.edu_course USING btree (tenant_id, status);


--
-- Name: idx_edu_enrollment_class; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_enrollment_class ON public.edu_enrollment USING btree (class_id, status);


--
-- Name: idx_edu_schedule_class; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_schedule_class ON public.edu_schedule USING btree (class_id, lesson_date);


--
-- Name: idx_edu_schedule_teacher; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_schedule_teacher ON public.edu_schedule USING btree (teacher_id, lesson_date);


--
-- Name: idx_edu_score_record_session; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_score_record_session ON public.edu_score_record USING btree (session_id, invalid);


--
-- Name: idx_edu_scoring_draw_session; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_scoring_draw_session ON public.edu_scoring_draw USING btree (session_id, status);


--
-- Name: idx_edu_scoring_event_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_scoring_event_status ON public.edu_scoring_event USING btree (tenant_id, status);


--
-- Name: idx_edu_scoring_result_rank; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_scoring_result_rank ON public.edu_scoring_result USING btree (event_id, rank_no);


--
-- Name: idx_edu_scoring_session_event; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_scoring_session_event ON public.edu_scoring_session USING btree (event_id, session_no);


--
-- Name: idx_edu_student_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_student_tenant ON public.edu_student USING btree (tenant_id, status);


--
-- Name: idx_edu_teacher_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_edu_teacher_tenant ON public.edu_teacher USING btree (tenant_id, status);


--
-- Name: idx_ele_contract_hash; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ele_contract_hash ON public.ele_contract USING btree (tenant_id, content_hash) WHERE ((deleted = 0) AND (content_hash IS NOT NULL));


--
-- Name: idx_ele_contract_list; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ele_contract_list ON public.ele_contract USING btree (tenant_id, dept_id, status, deleted, id DESC);


--
-- Name: idx_ele_seal_list; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ele_seal_list ON public.ele_seal USING btree (tenant_id, deleted, default_flag DESC, id DESC);


--
-- Name: idx_ele_template_list; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ele_template_list ON public.ele_contract_template USING btree (tenant_id, deleted, enabled, id DESC);


--
-- Name: idx_fin_balance_period; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_balance_period ON public.fin_balance USING btree (tenant_id, period);


--
-- Name: idx_fin_flow_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_flow_query ON public.fin_flow USING btree (tenant_id, dept_id, create_time);


--
-- Name: idx_fin_flow_voucher; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_flow_voucher ON public.fin_flow USING btree (voucher_id);


--
-- Name: idx_fin_settlement_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_settlement_query ON public.fin_settlement_method USING btree (tenant_id, status, deleted, sort);


--
-- Name: idx_fin_subject_parent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_subject_parent ON public.fin_subject USING btree (tenant_id, parent_id, deleted);


--
-- Name: idx_fin_subject_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_subject_query ON public.fin_subject USING btree (tenant_id, direction, status, deleted, sort);


--
-- Name: idx_fin_voucher_contract; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_voucher_contract ON public.fin_voucher USING btree (tenant_id, contract_id);


--
-- Name: idx_fin_voucher_no; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_voucher_no ON public.fin_voucher USING btree (tenant_id, voucher_no);


--
-- Name: idx_fin_voucher_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_voucher_project ON public.fin_voucher USING btree (tenant_id, project_id);


--
-- Name: idx_fin_voucher_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fin_voucher_query ON public.fin_voucher USING btree (tenant_id, biz_type, pay_time);


--
-- Name: idx_floorplan_variant_fp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_floorplan_variant_fp ON public.plan_floorplan_variant USING btree (tenant_id, floorplan_id, deleted);


--
-- Name: idx_fms_account_set_mobile; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_account_set_mobile ON public.fms_account_set USING btree (mobile);


--
-- Name: idx_fms_account_set_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_account_set_tenant_id ON public.fms_account_set USING btree (tenant_id);


--
-- Name: idx_fms_account_user_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_account_user_tenant_id ON public.fms_account_user USING btree (tenant_id);


--
-- Name: idx_fms_account_user_user_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_account_user_user_id ON public.fms_account_user USING btree (user_id);


--
-- Name: idx_fms_assist_combination_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_assist_combination_tenant_id ON public.fms_assist_combination USING btree (tenant_id);


--
-- Name: idx_fms_auxiliary_item_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_auxiliary_item_code ON public.fms_auxiliary_item USING btree (code);


--
-- Name: idx_fms_auxiliary_item_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_auxiliary_item_status ON public.fms_auxiliary_item USING btree (status);


--
-- Name: idx_fms_auxiliary_item_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_auxiliary_item_tenant_id ON public.fms_auxiliary_item USING btree (tenant_id);


--
-- Name: idx_fms_auxiliary_type_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_auxiliary_type_tenant_id ON public.fms_auxiliary_type USING btree (tenant_id);


--
-- Name: idx_fms_balance_sheet_config_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_balance_sheet_config_tenant_id ON public.fms_balance_sheet_config USING btree (tenant_id);


--
-- Name: idx_fms_balance_sheet_report_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_balance_sheet_report_tenant_id ON public.fms_balance_sheet_report USING btree (tenant_id);


--
-- Name: idx_fms_cash_flow_extend_config_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_cash_flow_extend_config_tenant_id ON public.fms_cash_flow_extend_config USING btree (tenant_id);


--
-- Name: idx_fms_cash_flow_extend_data_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_cash_flow_extend_data_tenant_id ON public.fms_cash_flow_extend_data USING btree (tenant_id);


--
-- Name: idx_fms_cash_flow_statement_config_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_cash_flow_statement_config_tenant_id ON public.fms_cash_flow_statement_config USING btree (tenant_id);


--
-- Name: idx_fms_cash_flow_statement_report_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_cash_flow_statement_report_tenant_id ON public.fms_cash_flow_statement_report USING btree (tenant_id);


--
-- Name: idx_fms_closing_period_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_closing_period_tenant_id ON public.fms_closing_period USING btree (tenant_id);


--
-- Name: idx_fms_closing_template_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_closing_template_tenant_id ON public.fms_closing_template USING btree (tenant_id);


--
-- Name: idx_fms_closing_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_closing_tenant_id ON public.fms_closing USING btree (tenant_id);


--
-- Name: idx_fms_closing_voucher_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_closing_voucher_tenant_id ON public.fms_closing_voucher USING btree (tenant_id);


--
-- Name: idx_fms_currency_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_currency_code ON public.fms_currency USING btree (code);


--
-- Name: idx_fms_currency_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_currency_tenant_id ON public.fms_currency USING btree (tenant_id);


--
-- Name: idx_fms_digest_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_digest_tenant_id ON public.fms_digest USING btree (tenant_id);


--
-- Name: idx_fms_finance_indicator_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_finance_indicator_code ON public.fms_finance_indicator USING btree (code);


--
-- Name: idx_fms_finance_indicator_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_finance_indicator_status ON public.fms_finance_indicator USING btree (status);


--
-- Name: idx_fms_finance_indicator_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_finance_indicator_tenant_id ON public.fms_finance_indicator USING btree (tenant_id);


--
-- Name: idx_fms_finance_parameter_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_finance_parameter_tenant_id ON public.fms_finance_parameter USING btree (tenant_id);


--
-- Name: idx_fms_income_statement_config_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_income_statement_config_tenant_id ON public.fms_income_statement_config USING btree (tenant_id);


--
-- Name: idx_fms_income_statement_report_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_income_statement_report_tenant_id ON public.fms_income_statement_report USING btree (tenant_id);


--
-- Name: idx_fms_initial_balance_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_initial_balance_tenant_id ON public.fms_initial_balance USING btree (tenant_id);


--
-- Name: idx_fms_subject_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_subject_code ON public.fms_subject USING btree (code);


--
-- Name: idx_fms_subject_parent_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_subject_parent_id ON public.fms_subject USING btree (parent_id);


--
-- Name: idx_fms_subject_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_subject_status ON public.fms_subject USING btree (status);


--
-- Name: idx_fms_subject_template_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_subject_template_code ON public.fms_subject_template USING btree (code);


--
-- Name: idx_fms_subject_template_parent_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_subject_template_parent_id ON public.fms_subject_template USING btree (parent_id);


--
-- Name: idx_fms_subject_template_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_subject_template_status ON public.fms_subject_template USING btree (status);


--
-- Name: idx_fms_subject_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_subject_tenant_id ON public.fms_subject USING btree (tenant_id);


--
-- Name: idx_fms_voucher_entry_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_voucher_entry_tenant_id ON public.fms_voucher_entry USING btree (tenant_id);


--
-- Name: idx_fms_voucher_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_voucher_status ON public.fms_voucher USING btree (status);


--
-- Name: idx_fms_voucher_template_category_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_voucher_template_category_id ON public.fms_voucher_template USING btree (category_id);


--
-- Name: idx_fms_voucher_template_category_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_voucher_template_category_tenant_id ON public.fms_voucher_template_category USING btree (tenant_id);


--
-- Name: idx_fms_voucher_template_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_voucher_template_tenant_id ON public.fms_voucher_template USING btree (tenant_id);


--
-- Name: idx_fms_voucher_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_voucher_tenant_id ON public.fms_voucher USING btree (tenant_id);


--
-- Name: idx_fms_voucher_word_tenant_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_fms_voucher_word_tenant_id ON public.fms_voucher_word USING btree (tenant_id);


--
-- Name: idx_iot_alert_event_dedup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_alert_event_dedup ON public.iot_alert_event USING btree (tenant_id, rule_id, object_id, create_time DESC);


--
-- Name: idx_iot_alert_event_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_alert_event_time ON public.iot_alert_event USING btree (tenant_id, create_time DESC);


--
-- Name: idx_iot_alert_rule_enabled; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_alert_rule_enabled ON public.iot_alert_rule USING btree (tenant_id, enabled);


--
-- Name: idx_iot_device_domain; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_device_domain ON public.iot_device USING btree (tenant_id, domain);


--
-- Name: idx_iot_device_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_device_project ON public.iot_device USING btree (tenant_id, project_id);


--
-- Name: idx_iot_device_virtual; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_device_virtual ON public.iot_device USING btree (tenant_id, is_virtual) WHERE (deleted = 0);


--
-- Name: idx_iot_dispatch_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_dispatch_project ON public.iot_dispatch USING btree (tenant_id, project_id);


--
-- Name: idx_iot_dispatch_scene; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_dispatch_scene ON public.iot_dispatch USING btree (tenant_id, scene_id, create_time);


--
-- Name: idx_iot_dispatch_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_dispatch_status ON public.iot_dispatch USING btree (tenant_id, status, create_time);


--
-- Name: idx_iot_grant_instance; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_grant_instance ON public.iot_instance_grant USING btree (tenant_id, instance_id, deleted);


--
-- Name: idx_iot_grant_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_grant_user ON public.iot_instance_grant USING btree (tenant_id, user_id, deleted);


--
-- Name: idx_iot_instance_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_instance_project ON public.iot_ha_instance USING btree (tenant_id, project_id) WHERE (deleted = 0);


--
-- Name: idx_iot_instance_space; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_instance_space ON public.iot_ha_instance USING btree (tenant_id, space_id) WHERE (deleted = 0);


--
-- Name: idx_iot_instance_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_instance_status ON public.iot_ha_instance USING btree (tenant_id, status);


--
-- Name: idx_iot_scene_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_scene_category ON public.iot_scene USING btree (tenant_id, category, status);


--
-- Name: idx_iot_scene_trigger; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_scene_trigger ON public.iot_scene USING btree (tenant_id, status) WHERE (trigger IS NOT NULL);


--
-- Name: idx_iot_space_path; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_space_path ON public.iot_space USING btree (tenant_id, path);


--
-- Name: idx_iot_space_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_iot_space_project ON public.iot_space USING btree (tenant_id, project_id, deleted);


--
-- Name: idx_kb_chunk_emb; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_kb_chunk_emb ON public.kb_chunk USING hnsw (embedding public.vector_cosine_ops) WITH (m='16', ef_construction='64');


--
-- Name: idx_kb_chunk_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_kb_chunk_tenant ON public.kb_chunk USING btree (tenant_id, brand_id);


--
-- Name: idx_kb_document_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_kb_document_tenant ON public.kb_document USING btree (tenant_id, brand_id, status) WHERE (deleted = 0);


--
-- Name: idx_mkt_game_activity_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mkt_game_activity_status ON public.mkt_game_activity USING btree (tenant_id, status);


--
-- Name: idx_mkt_game_draw_activity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mkt_game_draw_activity ON public.mkt_game_draw USING btree (activity_id, create_time);


--
-- Name: idx_mkt_game_prize_activity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mkt_game_prize_activity ON public.mkt_game_prize USING btree (activity_id, status);


--
-- Name: idx_plan_floorplan; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_floorplan ON public.plan_floorplan USING btree (tenant_id, plan_id);


--
-- Name: idx_plan_item; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_item ON public.plan_item USING btree (plan_id, room_id);


--
-- Name: idx_plan_item_device; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_item_device ON public.plan_item USING btree (tenant_id, device_id) WHERE (device_id IS NOT NULL);


--
-- Name: idx_plan_main_project_out; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_main_project_out ON public.plan_main USING btree (project_out_id) WHERE ((project_out_id IS NOT NULL) AND (deleted = 0));


--
-- Name: idx_plan_main_sale_order; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_main_sale_order ON public.plan_main USING btree (sale_order_id) WHERE ((sale_order_id IS NOT NULL) AND (deleted = 0));


--
-- Name: idx_plan_material_plan; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_material_plan ON public.plan_material USING btree (tenant_id, plan_id, deleted);


--
-- Name: idx_plan_opening_plan; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_opening_plan ON public.plan_opening USING btree (tenant_id, plan_id, deleted);


--
-- Name: idx_plan_opening_wall; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_opening_wall ON public.plan_opening USING btree (tenant_id, wall_id, deleted);


--
-- Name: idx_plan_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_query ON public.plan_main USING btree (tenant_id, dept_id, status, deleted);


--
-- Name: idx_plan_quote_item; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_quote_item ON public.plan_quote_item USING btree (quote_id);


--
-- Name: idx_plan_quote_qr; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_quote_qr ON public.plan_quote USING btree (qr_token);


--
-- Name: idx_plan_room; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_room ON public.plan_room USING btree (plan_id);


--
-- Name: idx_plan_room_floorplan; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_room_floorplan ON public.plan_room USING btree (tenant_id, floorplan_id);


--
-- Name: idx_plan_share_plan; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_share_plan ON public.plan_share USING btree (tenant_id, plan_id) WHERE (deleted = 0);


--
-- Name: idx_plan_template_item; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_template_item ON public.plan_template_item USING btree (tenant_id, template_id, deleted);


--
-- Name: idx_plan_wall_floorplan; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_wall_floorplan ON public.plan_wall USING btree (tenant_id, floorplan_id, deleted);


--
-- Name: idx_plan_wall_plan; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_plan_wall_plan ON public.plan_wall USING btree (tenant_id, plan_id, deleted);


--
-- Name: idx_prd_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_category ON public.prd_category USING btree (tenant_id, parent_id, deleted);


--
-- Name: idx_prd_customer_product_customer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_customer_product_customer ON public.prd_customer_product USING btree (tenant_id, customer_id, sort, deleted);


--
-- Name: idx_prd_customer_product_product; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_customer_product_product ON public.prd_customer_product USING btree (tenant_id, product_id, deleted);


--
-- Name: idx_prd_image_group_tree; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_image_group_tree ON public.prd_image_group USING btree (tenant_id, parent_id, deleted);


--
-- Name: idx_prd_level_price_product; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_level_price_product ON public.prd_price_level_price USING btree (tenant_id, product_id, deleted);


--
-- Name: idx_prd_material_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_material_query ON public.prd_material USING btree (tenant_id, status, deleted, category);


--
-- Name: idx_prd_point_icon_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_point_icon_type ON public.prd_point_icon USING btree (tenant_id, point_type, enabled, sort);


--
-- Name: idx_prd_price_level_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_price_level_query ON public.prd_price_level USING btree (tenant_id, status, sort, deleted);


--
-- Name: idx_prd_product_image_group; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_product_image_group ON public.prd_product_image USING btree (group_id, sort) WHERE (deleted = 0);


--
-- Name: idx_prd_product_image_product; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_product_image_product ON public.prd_product_image USING btree (product_id, sort) WHERE (deleted = 0);


--
-- Name: idx_prd_product_public; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_product_public ON public.prd_product USING btree (scope, category_id) WHERE ((deleted = 0) AND (scope = 2));


--
-- Name: idx_prd_product_scope; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_product_scope ON public.prd_product USING btree (scope, status) WHERE (deleted = 0);


--
-- Name: idx_prd_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prd_query ON public.prd_product USING btree (tenant_id, category_id, brand_id, status, deleted);


--
-- Name: idx_prj_project_contract; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prj_project_contract ON public.prj_project USING btree (tenant_id, contract_id);


--
-- Name: idx_prj_project_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prj_project_query ON public.prj_project USING btree (tenant_id, dept_id, status, deleted);


--
-- Name: idx_prj_project_sign_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prj_project_sign_status ON public.prj_project USING btree (tenant_id, dept_id, sign_status, deleted);


--
-- Name: idx_prj_project_sign_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prj_project_sign_time ON public.prj_project USING btree (tenant_id, create_time);


--
-- Name: idx_prj_project_sign_time_real; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prj_project_sign_time_real ON public.prj_project USING btree (tenant_id, sign_time DESC) WHERE ((deleted = 0) AND (sign_time IS NOT NULL));


--
-- Name: idx_prj_task_owner; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prj_task_owner ON public.prj_task USING btree (tenant_id, owner_id, status);


--
-- Name: idx_pur_approval_log_doc; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_approval_log_doc ON public.pur_approval_log USING btree (tenant_id, doc_type, doc_id, deleted);


--
-- Name: idx_pur_contract_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_contract_query ON public.pur_contract USING btree (tenant_id, status, supplier_id, deleted);


--
-- Name: idx_pur_order_contract; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_order_contract ON public.pur_order USING btree (tenant_id, contract_id) WHERE (contract_id IS NOT NULL);


--
-- Name: idx_pur_order_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_order_dept ON public.pur_order USING btree (tenant_id, dept_id, create_time);


--
-- Name: idx_pur_order_item_batch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_order_item_batch ON public.pur_order_item USING btree (tenant_id, product_id, batch_no);


--
-- Name: idx_pur_order_item_order; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_order_item_order ON public.pur_order_item USING btree (order_id);


--
-- Name: idx_pur_order_item_product; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_order_item_product ON public.pur_order_item USING btree (tenant_id, product_id);


--
-- Name: idx_pur_order_no; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_order_no ON public.pur_order USING btree (tenant_id, order_no);


--
-- Name: idx_pur_order_source_no; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_order_source_no ON public.pur_order USING btree (tenant_id, source_no);


--
-- Name: idx_pur_order_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_order_status ON public.pur_order USING btree (tenant_id, status);


--
-- Name: idx_pur_order_supplier; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_order_supplier ON public.pur_order USING btree (tenant_id, supplier_id);


--
-- Name: idx_pur_requisition_item_req; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_requisition_item_req ON public.pur_requisition_item USING btree (tenant_id, req_id, deleted);


--
-- Name: idx_pur_requisition_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_requisition_query ON public.pur_requisition USING btree (tenant_id, status, project_id, deleted);


--
-- Name: idx_pur_stock_prep_item_prep; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_stock_prep_item_prep ON public.pur_stock_prep_item USING btree (tenant_id, prep_id, deleted);


--
-- Name: idx_pur_stock_prep_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_stock_prep_query ON public.pur_stock_prep USING btree (tenant_id, status, warehouse_id, deleted);


--
-- Name: idx_pur_supplier_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pur_supplier_query ON public.pur_supplier USING btree (tenant_id, status, deleted);


--
-- Name: idx_stock_balance_product; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_balance_product ON public.stock_balance USING btree (tenant_id, product_id, deleted);


--
-- Name: idx_stock_batch_fefo; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_batch_fefo ON public.stock_batch USING btree (tenant_id, product_id, expire_date, deleted);


--
-- Name: idx_stock_batch_warehouse; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_batch_warehouse ON public.stock_batch USING btree (tenant_id, warehouse_id, product_id, deleted);


--
-- Name: idx_stock_flow; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_flow ON public.stock_flow USING btree (tenant_id, product_id, create_time DESC);


--
-- Name: idx_stock_flow_biz; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_flow_biz ON public.stock_flow USING btree (tenant_id, biz_type, biz_no);


--
-- Name: idx_stock_flow_source; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_flow_source ON public.stock_flow USING btree (tenant_id, source_type, biz_no);


--
-- Name: idx_stock_inout_type_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_inout_type_query ON public.stock_inout_type USING btree (tenant_id, status, deleted, sort);


--
-- Name: idx_stock_project_out_item_out; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_project_out_item_out ON public.stock_project_out_item USING btree (tenant_id, out_id, deleted);


--
-- Name: idx_stock_project_out_item_stage; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_project_out_item_stage ON public.stock_project_out_item USING btree (tenant_id, stage_name, deleted);


--
-- Name: idx_stock_project_out_project; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_project_out_project ON public.stock_project_out USING btree (tenant_id, project_id, deleted);


--
-- Name: idx_stock_project_out_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_project_out_query ON public.stock_project_out USING btree (tenant_id, status, warehouse_id, deleted);


--
-- Name: idx_stock_sale_order_customer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_sale_order_customer ON public.stock_sale_order USING btree (tenant_id, customer_id, deleted);


--
-- Name: idx_stock_sale_order_item_order; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_sale_order_item_order ON public.stock_sale_order_item USING btree (tenant_id, order_id, deleted);


--
-- Name: idx_stock_sale_order_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_sale_order_query ON public.stock_sale_order USING btree (tenant_id, status, warehouse_id, deleted);


--
-- Name: idx_stock_sn_code_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_sn_code_lookup ON public.stock_sn_log USING btree (tenant_id, sn_code, deleted);


--
-- Name: idx_stock_sn_out_biz; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_sn_out_biz ON public.stock_sn_log USING btree (tenant_id, out_biz_no, deleted);


--
-- Name: idx_stock_sn_product_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_sn_product_status ON public.stock_sn_log USING btree (tenant_id, product_id, status, deleted);


--
-- Name: idx_stock_take_item_take; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_take_item_take ON public.stock_take_item USING btree (tenant_id, take_id, deleted);


--
-- Name: idx_stock_take_query; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stock_take_query ON public.stock_take USING btree (tenant_id, status, warehouse_id, deleted);


--
-- Name: idx_wscb_create_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_wscb_create_time ON public.biz_wanshifu_callback_log USING btree (create_time DESC);


--
-- Name: idx_wscb_order_no; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_wscb_order_no ON public.biz_wanshifu_callback_log USING btree (third_order_no) WHERE (third_order_no IS NOT NULL);


--
-- Name: uk_3dm_product_lod_hash; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_3dm_product_lod_hash ON public.prd_product_3d_model USING btree (product_id, lod, file_hash) WHERE (deleted = 0);


--
-- Name: uk_agent_key_prefix; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_agent_key_prefix ON public.agent_api_key USING btree (key_prefix);


--
-- Name: uk_agent_llm_config_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_agent_llm_config_name ON public.agent_llm_config USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_agent_policy; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_agent_policy ON public.agent_policy USING btree (robot_user_id) WHERE (deleted = 0);


--
-- Name: uk_agent_tool; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_agent_tool ON public.agent_tool USING btree (robot_user_id, tool_name) WHERE (deleted = 0);


--
-- Name: uk_biz_acceptance_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_biz_acceptance_no ON public.biz_acceptance USING btree (tenant_id, acceptance_no) WHERE (deleted = 0);


--
-- Name: uk_biz_acceptance_stage; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_biz_acceptance_stage ON public.biz_acceptance USING btree (tenant_id, project_id, stage_name) WHERE ((deleted = 0) AND (status = ANY (ARRAY[1, 2, 3])));


--
-- Name: uk_biz_dispatch_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_biz_dispatch_no ON public.biz_dispatch_order USING btree (tenant_id, dispatch_no) WHERE (deleted = 0);


--
-- Name: uk_biz_dispatch_slot; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_biz_dispatch_slot ON public.biz_dispatch_order USING btree (tenant_id, project_id, stage_name) WHERE ((deleted = 0) AND (status <> 6));


--
-- Name: uk_biz_inspection_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_biz_inspection_no ON public.biz_inspection USING btree (tenant_id, inspection_no) WHERE (deleted = 0);


--
-- Name: uk_biz_verify_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_biz_verify_code ON public.biz_verify_code USING btree (tenant_id, code) WHERE (deleted = 0);


--
-- Name: uk_brand_config_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_brand_config_tenant ON public.brand_config USING btree (tenant_id) WHERE (deleted = 0);


--
-- Name: uk_brand_kb_config_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_brand_kb_config_name ON public.brand_kb_config USING btree (tenant_id, brand_id, name) WHERE (deleted = 0);


--
-- Name: uk_brand_theme_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_brand_theme_code ON public.brand_theme USING btree (theme_code) WHERE (deleted = 0);


--
-- Name: uk_crm_aftersale_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_aftersale_no ON public.crm_aftersale USING btree (tenant_id, ticket_no) WHERE (deleted = 0);


--
-- Name: uk_crm_aftersale_solution_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_aftersale_solution_name ON public.crm_aftersale_solution USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_crm_aftersale_type_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_aftersale_type_name ON public.crm_aftersale_type USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_crm_cfv_customer_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_cfv_customer_key ON public.crm_customer_field_value USING btree (tenant_id, customer_id, field_key) WHERE (deleted = 0);


--
-- Name: uk_crm_channel_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_channel_code ON public.crm_channel USING btree (tenant_id, code) WHERE ((deleted = 0) AND (code IS NOT NULL));


--
-- Name: uk_crm_channel_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_channel_name ON public.crm_channel USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_crm_customer_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_customer_no ON public.crm_customer USING btree (tenant_id, customer_no) WHERE ((customer_no IS NOT NULL) AND (deleted = 0));


--
-- Name: uk_crm_customer_phone; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_customer_phone ON public.crm_customer USING btree (tenant_id, phone) WHERE ((deleted = 0) AND (phone IS NOT NULL));


--
-- Name: uk_crm_field_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_field_key ON public.crm_field_def USING btree (tenant_id, field_key) WHERE (deleted = 0);


--
-- Name: uk_crm_search_field_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_search_field_key ON public.crm_search_field USING btree (tenant_id, field_key) WHERE (deleted = 0);


--
-- Name: uk_crm_setting_dict_label; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_crm_setting_dict_label ON public.crm_setting_dict USING btree (tenant_id, dict_key, dict_label) WHERE (deleted = 0);


--
-- Name: uk_doc_page_image; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_doc_page_image ON public.doc_page_image USING btree (tenant_id, page_type) WHERE (deleted = 0);


--
-- Name: uk_edu_attendance; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_edu_attendance ON public.edu_attendance USING btree (schedule_id, student_id) WHERE (deleted = 0);


--
-- Name: uk_edu_enrollment; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_edu_enrollment ON public.edu_enrollment USING btree (tenant_id, student_id, class_id) WHERE (deleted = 0);


--
-- Name: uk_edu_score_record; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_edu_score_record ON public.edu_score_record USING btree (tenant_id, session_id, openid) WHERE (deleted = 0);


--
-- Name: uk_edu_scoring_result; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_edu_scoring_result ON public.edu_scoring_result USING btree (tenant_id, event_id, teacher_id) WHERE (deleted = 0);


--
-- Name: uk_edu_student_phone; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_edu_student_phone ON public.edu_student USING btree (tenant_id, phone) WHERE ((deleted = 0) AND (phone IS NOT NULL));


--
-- Name: uk_ele_contract_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_ele_contract_no ON public.ele_contract USING btree (tenant_id, contract_no) WHERE (deleted = 0);


--
-- Name: uk_ele_seal_default; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_ele_seal_default ON public.ele_seal USING btree (tenant_id) WHERE ((deleted = 0) AND (default_flag = 1) AND (enabled = 1));


--
-- Name: uk_ele_template_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_ele_template_no ON public.ele_contract_template USING btree (tenant_id, template_no) WHERE (deleted = 0);


--
-- Name: uk_fin_balance_dept_period; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_fin_balance_dept_period ON public.fin_balance USING btree (tenant_id, dept_id, period) WHERE (deleted = 0);


--
-- Name: uk_fin_settlement_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_fin_settlement_code ON public.fin_settlement_method USING btree (tenant_id, code) WHERE (deleted = 0);


--
-- Name: uk_fin_settlement_default; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_fin_settlement_default ON public.fin_settlement_method USING btree (tenant_id) WHERE ((deleted = 0) AND is_default);


--
-- Name: uk_fin_settlement_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_fin_settlement_name ON public.fin_settlement_method USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_fin_subject_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_fin_subject_code ON public.fin_subject USING btree (tenant_id, direction, code) WHERE (deleted = 0);


--
-- Name: uk_fin_subject_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_fin_subject_name ON public.fin_subject USING btree (tenant_id, direction, name) WHERE (deleted = 0);


--
-- Name: uk_fin_voucher_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_fin_voucher_no ON public.fin_voucher USING btree (tenant_id, voucher_no) WHERE ((deleted = 0) AND (voucher_no IS NOT NULL));


--
-- Name: uk_floorplan_variant_style; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_floorplan_variant_style ON public.plan_floorplan_variant USING btree (tenant_id, floorplan_id, style) WHERE (deleted = 0);


--
-- Name: uk_iot_alert_rule_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_alert_rule_name ON public.iot_alert_rule USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_iot_device_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_device_entity ON public.iot_device USING btree (tenant_id, instance_id, entity_id) WHERE (deleted = 0);


--
-- Name: uk_iot_frp_server_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_frp_server_name ON public.iot_frp_server USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_iot_grant_instance_user; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_grant_instance_user ON public.iot_instance_grant USING btree (tenant_id, instance_id, user_id) WHERE (deleted = 0);


--
-- Name: uk_iot_hall_config_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_hall_config_tenant ON public.iot_hall_config USING btree (tenant_id) WHERE (deleted = 0);


--
-- Name: uk_iot_instance_frp_port; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_instance_frp_port ON public.iot_ha_instance USING btree (frp_server_id, frp_remote_port) WHERE ((deleted = 0) AND (frp_enabled = true) AND (frp_remote_port IS NOT NULL));


--
-- Name: uk_iot_instance_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_instance_name ON public.iot_ha_instance USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_iot_scene_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_scene_name ON public.iot_scene USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_iot_scene_template_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_scene_template_code ON public.iot_scene_template USING btree (tenant_id, code) WHERE (deleted = 0);


--
-- Name: uk_iot_space_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_iot_space_name ON public.iot_space USING btree (tenant_id, project_id, parent_id, name) WHERE (deleted = 0);


--
-- Name: uk_kb_chunk_doc_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_kb_chunk_doc_idx ON public.kb_chunk USING btree (doc_id, chunk_index);


--
-- Name: uk_kb_embedding_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_kb_embedding_tenant ON public.kb_embedding_config USING btree (tenant_id) WHERE (deleted = 0);


--
-- Name: uk_mkt_game_sign; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_mkt_game_sign ON public.mkt_game_sign USING btree (tenant_id, activity_id, openid, sign_date) WHERE (deleted = 0);


--
-- Name: uk_mkt_game_user; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_mkt_game_user ON public.mkt_game_user USING btree (tenant_id, activity_id, openid) WHERE (deleted = 0);


--
-- Name: uk_plan_config_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_plan_config_tenant ON public.plan_config USING btree (tenant_id) WHERE (deleted = 0);


--
-- Name: uk_plan_doc_plan; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_plan_doc_plan ON public.plan_doc USING btree (tenant_id, plan_id) WHERE (deleted = 0);


--
-- Name: uk_plan_main_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_plan_main_no ON public.plan_main USING btree (tenant_id, plan_no) WHERE ((deleted = 0) AND (plan_no IS NOT NULL));


--
-- Name: uk_plan_quote_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_plan_quote_no ON public.plan_quote USING btree (quote_no);


--
-- Name: uk_plan_share_token; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_plan_share_token ON public.plan_share USING btree (token) WHERE (deleted = 0);


--
-- Name: uk_prd_barcode; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_barcode ON public.prd_product USING btree (tenant_id, barcode) WHERE ((barcode IS NOT NULL) AND (deleted = 0));


--
-- Name: uk_prd_brand; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_brand ON public.prd_brand USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_prd_customer_product; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_customer_product ON public.prd_customer_product USING btree (tenant_id, customer_id, product_id) WHERE (deleted = 0);


--
-- Name: uk_prd_image_group_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_image_group_name ON public.prd_image_group USING btree (tenant_id, parent_id, name) WHERE (deleted = 0);


--
-- Name: uk_prd_level_price; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_level_price ON public.prd_price_level_price USING btree (tenant_id, product_id, price_level_id) WHERE (deleted = 0);


--
-- Name: uk_prd_point_icon_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_point_icon_key ON public.prd_point_icon USING btree (tenant_id, icon_key) WHERE (deleted = 0);


--
-- Name: uk_prd_price_level_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_price_level_code ON public.prd_price_level USING btree (tenant_id, code) WHERE (deleted = 0);


--
-- Name: uk_prd_price_level_default; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_price_level_default ON public.prd_price_level USING btree (tenant_id) WHERE ((deleted = 0) AND (is_default = true));


--
-- Name: uk_prd_product_image_main; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_product_image_main ON public.prd_product_image USING btree (tenant_id, product_id) WHERE ((image_type = 1) AND (deleted = 0));


--
-- Name: uk_prd_product_image_url; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prd_product_image_url ON public.prd_product_image USING btree (tenant_id, product_id, url) WHERE (deleted = 0);


--
-- Name: uk_prj_task; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_prj_task ON public.prj_task USING btree (project_id, stage_name, action);


--
-- Name: uk_pur_contract_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_pur_contract_no ON public.pur_contract USING btree (tenant_id, contract_no) WHERE (deleted = 0);


--
-- Name: uk_pur_order_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_pur_order_no ON public.pur_order USING btree (tenant_id, order_no) WHERE ((deleted = 0) AND (order_no IS NOT NULL));


--
-- Name: uk_pur_requisition_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_pur_requisition_no ON public.pur_requisition USING btree (tenant_id, req_no) WHERE (deleted = 0);


--
-- Name: uk_pur_stock_prep_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_pur_stock_prep_no ON public.pur_stock_prep USING btree (tenant_id, prep_no) WHERE (deleted = 0);


--
-- Name: uk_pur_supplier_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_pur_supplier_name ON public.pur_supplier USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_screen_share_token_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_screen_share_token_tenant ON public.screen_share_token USING btree (tenant_id) WHERE (deleted = 0);


--
-- Name: uk_screen_share_token_token; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_screen_share_token_token ON public.screen_share_token USING btree (token) WHERE (deleted = 0);


--
-- Name: uk_screen_widget_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_screen_widget_key ON public.screen_widget_config USING btree (tenant_id, widget_key) WHERE (deleted = 0);


--
-- Name: uk_stock_balance; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_balance ON public.stock_balance USING btree (tenant_id, warehouse_id, product_id, COALESCE(batch_no, ''::character varying)) WHERE (deleted = 0);


--
-- Name: uk_stock_batch_warehouse_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_batch_warehouse_no ON public.stock_batch USING btree (tenant_id, COALESCE(warehouse_id, (0)::bigint), product_id, batch_no) WHERE (deleted = 0);


--
-- Name: uk_stock_inout_type_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_inout_type_code ON public.stock_inout_type USING btree (tenant_id, code) WHERE (deleted = 0);


--
-- Name: uk_stock_inout_type_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_inout_type_name ON public.stock_inout_type USING btree (tenant_id, name) WHERE (deleted = 0);


--
-- Name: uk_stock_project_out_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_project_out_no ON public.stock_project_out USING btree (tenant_id, out_no) WHERE (deleted = 0);


--
-- Name: uk_stock_sale_order_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_sale_order_no ON public.stock_sale_order USING btree (tenant_id, order_no) WHERE (deleted = 0);


--
-- Name: uk_stock_sn_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_sn_code ON public.stock_sn_log USING btree (tenant_id, product_id, sn_code) WHERE (deleted = 0);


--
-- Name: uk_stock_take_item; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_take_item ON public.stock_take_item USING btree (tenant_id, take_id, product_id, COALESCE(batch_no, ''::character varying)) WHERE (deleted = 0);


--
-- Name: uk_stock_take_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_take_no ON public.stock_take USING btree (tenant_id, take_no) WHERE (deleted = 0);


--
-- Name: uk_stock_warehouse_default; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_stock_warehouse_default ON public.stock_warehouse USING btree (tenant_id) WHERE ((is_default = true) AND (deleted = 0));


--
-- Name: uk_workbench_widget_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_workbench_widget_key ON public.workbench_widget_config USING btree (tenant_id, widget_key) WHERE (deleted = 0);


--
-- PostgreSQL database dump complete
--

\unrestrict ng3Uj3oMEWd7RR4KouaCuVV9pbcPKC8HZQ6TvkSqyThEoag1YK8HcaM1VUxuUc1


-- ---
--
-- PostgreSQL database dump
--


-- Dumped from database version 18.7 (Debian 18.7-1.pgdg12+2)
-- Dumped by pg_dump version 18.7 (Debian 18.7-1.pgdg12+2)

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: saas_pay_order; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.saas_pay_order (
    id bigint CONSTRAINT pay_order_id_not_null NOT NULL,
    tenant_id bigint DEFAULT 1 CONSTRAINT pay_order_tenant_id_not_null NOT NULL,
    order_no character varying(64) CONSTRAINT pay_order_order_no_not_null NOT NULL,
    biz_type smallint DEFAULT 9 CONSTRAINT pay_order_biz_type_not_null NOT NULL,
    biz_ref character varying(64) DEFAULT NULL::character varying,
    subject character varying(128) CONSTRAINT pay_order_subject_not_null NOT NULL,
    amount bigint CONSTRAINT pay_order_amount_not_null NOT NULL,
    currency character varying(8) DEFAULT 'CNY'::character varying CONSTRAINT pay_order_currency_not_null NOT NULL,
    openid character varying(64) DEFAULT NULL::character varying,
    status smallint DEFAULT 0 CONSTRAINT pay_order_status_not_null NOT NULL,
    prepay_id character varying(128) DEFAULT NULL::character varying,
    transaction_id character varying(64) DEFAULT NULL::character varying,
    pay_time timestamp without time zone,
    expire_time timestamp without time zone,
    callback_raw text,
    remark character varying(255) DEFAULT NULL::character varying,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP CONSTRAINT pay_order_create_time_not_null NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP CONSTRAINT pay_order_update_time_not_null NOT NULL,
    deleted smallint DEFAULT 0 CONSTRAINT pay_order_deleted_not_null NOT NULL
);


--
-- Name: COLUMN saas_pay_order.order_no; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.saas_pay_order.order_no IS '商户订单号，本项目生成，全局唯一';


--
-- Name: COLUMN saas_pay_order.amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.saas_pay_order.amount IS '金额，单位：分；微信 v3 接口本身就是 int 分，不用元避免精度问题';


--
-- Name: COLUMN saas_pay_order.callback_raw; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.saas_pay_order.callback_raw IS '微信回调原文，出问题时唯一能自证的凭据';


--
-- Name: system_user_grant; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.system_user_grant (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    user_id bigint NOT NULL,
    menu_id bigint NOT NULL,
    grant_type smallint DEFAULT 1 NOT NULL,
    expire_time timestamp without time zone,
    reason character varying(200),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);


--
-- Name: TABLE system_user_grant; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.system_user_grant IS '员工个体授权（角色之外的额外授予 / 显式拒绝）';


--
-- Name: COLUMN system_user_grant.user_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.system_user_grant.user_id IS '被授权的员工（system_users.id）';


--
-- Name: COLUMN system_user_grant.menu_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.system_user_grant.menu_id IS '权限点（system_menu.id，type=3 按钮）';


--
-- Name: COLUMN system_user_grant.grant_type; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.system_user_grant.grant_type IS '1 额外授予 2 显式拒绝（拒绝优先于角色）';


--
-- Name: COLUMN system_user_grant.expire_time; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.system_user_grant.expire_time IS '到期时间，为空表示永久有效';


--
-- Name: COLUMN system_user_grant.reason; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.system_user_grant.reason IS '授权原因，审计用';


--
-- Name: saas_pay_order pay_order_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.saas_pay_order
    ADD CONSTRAINT pay_order_pkey PRIMARY KEY (id);


--
-- Name: system_user_grant system_user_grant_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.system_user_grant
    ADD CONSTRAINT system_user_grant_pkey PRIMARY KEY (id);


--
-- Name: idx_pay_order_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pay_order_status ON public.saas_pay_order USING btree (tenant_id, status, create_time);


--
-- Name: idx_pay_order_transaction; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pay_order_transaction ON public.saas_pay_order USING btree (transaction_id);


--
-- Name: idx_system_user_grant_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_system_user_grant_user ON public.system_user_grant USING btree (tenant_id, user_id, deleted);


--
-- Name: uk_pay_order_no; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_pay_order_no ON public.saas_pay_order USING btree (tenant_id, order_no) WHERE (deleted = 0);


--
-- Name: uk_system_user_grant_user_menu; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uk_system_user_grant_user_menu ON public.system_user_grant USING btree (tenant_id, user_id, menu_id) WHERE (deleted = 0);


--
-- PostgreSQL database dump complete
--



-- 上游基线 sql 较旧，补上当前 DO 需要的列
ALTER TABLE public.system_oauth2_client ADD COLUMN IF NOT EXISTS user_id bigint;

--
-- 板块开关（1.0.4）：默认值来自 ModuleRegistry，这里只存「与默认不同」的行
--
CREATE TABLE IF NOT EXISTS public.saas_module_setting (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    module_code character varying(64) NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    sort integer,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

ALTER TABLE ONLY public.saas_module_setting
    ADD CONSTRAINT saas_module_setting_pkey PRIMARY KEY (id);

CREATE UNIQUE INDEX IF NOT EXISTS uk_saas_module_setting_tenant_code
    ON public.saas_module_setting USING btree (tenant_id, module_code) WHERE (deleted = 0);

--
-- 板块联动规则（1.0.6）：只存租户配置过的行（没配置过 = 未启用），规则定义在 LinkageRuleRegistry
--
CREATE TABLE IF NOT EXISTS public.saas_linkage_rule (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    rule_code character varying(64) NOT NULL,
    enabled boolean DEFAULT false NOT NULL,
    config_json text,
    trigger_count integer DEFAULT 0 NOT NULL,
    last_trigger_time timestamp without time zone,
    last_trigger_result character varying(255),
    last_trigger_ref character varying(64),
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

ALTER TABLE ONLY public.saas_linkage_rule
    ADD CONSTRAINT saas_linkage_rule_pkey PRIMARY KEY (id);

CREATE UNIQUE INDEX IF NOT EXISTS uk_saas_linkage_rule_tenant_code
    ON public.saas_linkage_rule USING btree (tenant_id, rule_code) WHERE (deleted = 0);

-- 4.5) FMS 主键序列（DO 使用 @KeySequence；PostgreSQL 下 id-type=NONE 会自动适配为 INPUT 走序列）
--      起始值避开 1.0.7 种子内置的小号 id（107xxx），后续新建账套/科目/凭证不会撞主键
CREATE SEQUENCE IF NOT EXISTS public.fms_account_set_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_account_user_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_assist_combination_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_auxiliary_item_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_auxiliary_type_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_balance_sheet_config_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_balance_sheet_report_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_cash_flow_extend_config_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_cash_flow_extend_data_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_cash_flow_statement_config_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_cash_flow_statement_report_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_closing_period_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_closing_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_closing_template_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_closing_voucher_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_currency_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_digest_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_finance_indicator_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_finance_parameter_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_income_statement_config_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_income_statement_report_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_initial_balance_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_report_template_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_subject_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_subject_template_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_entry_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_template_category_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_template_seq START WITH 10000001;
CREATE SEQUENCE IF NOT EXISTS public.fms_voucher_word_seq START WITH 10000001;

-- 4.6) 1.0.10 分享页回执（与 migrations/1.0.10.sql 同构，幂等）
CREATE TABLE IF NOT EXISTS public.plan_share_receipt (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    share_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    receipt_type smallint NOT NULL,
    content character varying(500),
    contact_name character varying(60),
    contact_phone character varying(30),
    status smallint DEFAULT 0 NOT NULL,
    handle_remark character varying(255),
    handle_time timestamp without time zone,
    handler_id bigint,
    submit_ip character varying(64),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'plan_share_receipt_pkey'
    ) THEN
        ALTER TABLE public.plan_share_receipt ADD CONSTRAINT plan_share_receipt_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_plan_share_receipt_share
    ON public.plan_share_receipt USING btree (tenant_id, share_id) WHERE (deleted = 0);

CREATE INDEX IF NOT EXISTS idx_plan_share_receipt_plan
    ON public.plan_share_receipt USING btree (tenant_id, plan_id) WHERE (deleted = 0);

COMMENT ON TABLE public.plan_share_receipt IS '方案分享页客户回执（确认方案 / 有疑问 / 想调整方案 / 预约沟通）';
COMMENT ON COLUMN public.plan_share_receipt.share_id IS '所属分享记录 plan_share.id';
COMMENT ON COLUMN public.plan_share_receipt.plan_id IS '所属方案 plan_main.id（冗余，便于按方案汇总）';
COMMENT ON COLUMN public.plan_share_receipt.receipt_type IS '1=确认方案 2=有疑问 3=想调整方案 4=预约沟通';
COMMENT ON COLUMN public.plan_share_receipt.status IS '0=待处理 1=已处理';
COMMENT ON COLUMN public.plan_share_receipt.handle_remark IS '销售处理备注';
COMMENT ON COLUMN public.plan_share_receipt.submit_ip IS '提交来源 IP（仅内部审计，不对外返回）';

-- 4.7) 1.0.12 乐观锁 revision 列（与 migrations/1.0.12.sql 同构，幂等）
DO $$
BEGIN
    IF to_regclass('public.plan_main') IS NOT NULL THEN
        ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS revision integer NOT NULL DEFAULT 0;
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.plan_floorplan') IS NOT NULL THEN
        ALTER TABLE public.plan_floorplan ADD COLUMN IF NOT EXISTS revision integer NOT NULL DEFAULT 0;
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.prj_project') IS NOT NULL THEN
        ALTER TABLE public.prj_project ADD COLUMN IF NOT EXISTS revision integer NOT NULL DEFAULT 0;
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.prd_product') IS NOT NULL THEN
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS revision integer NOT NULL DEFAULT 0;
    END IF;
END $$;

-- 4.8) 1.0.12 分享活动时间线（与 migrations/1.0.12.sql 同构，幂等）
CREATE TABLE IF NOT EXISTS public.plan_share_activity (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    share_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    activity_type character varying(16) NOT NULL,
    page_no integer,
    dwell_ms integer,
    detail character varying(255),
    client_ip character varying(64),
    user_agent character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'plan_share_activity_pkey'
    ) THEN
        ALTER TABLE public.plan_share_activity ADD CONSTRAINT plan_share_activity_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_plan_share_activity_share
    ON public.plan_share_activity USING btree (tenant_id, share_id, create_time DESC) WHERE (deleted = 0);

CREATE INDEX IF NOT EXISTS idx_plan_share_activity_plan
    ON public.plan_share_activity USING btree (tenant_id, plan_id, create_time DESC) WHERE (deleted = 0);

COMMENT ON TABLE public.plan_share_activity IS '方案分享页活动时间线（打开 / 翻页 / 停留 / 回执 / 设备操作）';
COMMENT ON COLUMN public.plan_share_activity.share_id IS '所属分享记录 plan_share.id';
COMMENT ON COLUMN public.plan_share_activity.plan_id IS '所属方案 plan_main.id（冗余，便于按方案汇总）';
COMMENT ON COLUMN public.plan_share_activity.activity_type IS 'open=打开 page=翻页 dwell=停留 receipt=回执 control=设备操作';
COMMENT ON COLUMN public.plan_share_activity.page_no IS '翻页页码（page 类型使用）';
COMMENT ON COLUMN public.plan_share_activity.dwell_ms IS '本次可见停留时长毫秒（dwell 类型使用）';
COMMENT ON COLUMN public.plan_share_activity.detail IS '活动详情（截断 200 字符；不写客户联系方式 / 留言正文）';
COMMENT ON COLUMN public.plan_share_activity.client_ip IS '来源 IP（仅内部审计，管理端时间线不返回）';
COMMENT ON COLUMN public.plan_share_activity.user_agent IS '浏览器 UA（仅内部审计，管理端时间线不返回）';

-- 4.9) 1.0.12 AI 用量账本（与 migrations/1.0.12.sql 同构，幂等）
CREATE TABLE IF NOT EXISTS public.ai_usage_record (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    user_id bigint,
    scene character varying(32) NOT NULL,
    provider character varying(32),
    model character varying(96),
    request_id character varying(64),
    prompt_tokens integer DEFAULT 0 NOT NULL,
    completion_tokens integer DEFAULT 0 NOT NULL,
    total_tokens integer DEFAULT 0 NOT NULL,
    amount numeric(14,6) DEFAULT 0 NOT NULL,
    currency character varying(8) DEFAULT 'CNY'::character varying NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    duration_ms integer,
    error_msg character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'ai_usage_record_pkey'
    ) THEN
        ALTER TABLE public.ai_usage_record ADD CONSTRAINT ai_usage_record_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_usage_request
    ON public.ai_usage_record USING btree (tenant_id, request_id)
    WHERE (request_id IS NOT NULL AND deleted = 0);

CREATE INDEX IF NOT EXISTS idx_ai_usage_record_time
    ON public.ai_usage_record USING btree (tenant_id, create_time DESC) WHERE (deleted = 0);

COMMENT ON TABLE public.ai_usage_record IS 'AI 调用用量账本（token / 费用 / 成败状态），按 request_id 幂等记账';
COMMENT ON COLUMN public.ai_usage_record.user_id IS '调用后台用户编号；公开 / 匿名调用可为空';
COMMENT ON COLUMN public.ai_usage_record.scene IS '业务场景，如 chat / extract / summary';
COMMENT ON COLUMN public.ai_usage_record.provider IS '模型厂商（openai / ollama / custom 等）';
COMMENT ON COLUMN public.ai_usage_record.model IS '实际模型名';
COMMENT ON COLUMN public.ai_usage_record.request_id IS '调用请求编号；同租户同 requestId 不重复记账';
COMMENT ON COLUMN public.ai_usage_record.prompt_tokens IS '输入 token 数';
COMMENT ON COLUMN public.ai_usage_record.completion_tokens IS '输出 token 数';
COMMENT ON COLUMN public.ai_usage_record.total_tokens IS '总 token 数（空 / 0 时 = prompt + completion）';
COMMENT ON COLUMN public.ai_usage_record.amount IS '本次费用（元，按能力配置单价计算；无配置按 0）';
COMMENT ON COLUMN public.ai_usage_record.currency IS '费用币种，默认 CNY';
COMMENT ON COLUMN public.ai_usage_record.status IS '1=成功 2=失败 3=降级';
COMMENT ON COLUMN public.ai_usage_record.duration_ms IS '调用耗时毫秒';
COMMENT ON COLUMN public.ai_usage_record.error_msg IS '失败 / 降级原因（截断 255）';

-- 4.10) 1.0.12 写接口幂等记录（与 migrations/1.0.12.sql 同构，幂等）
CREATE TABLE IF NOT EXISTS public.saas_idempotency_record (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    idem_key character varying(64) NOT NULL,
    user_id bigint DEFAULT 0 NOT NULL,
    method character varying(8),
    path character varying(255),
    body_hash character varying(64) NOT NULL,
    response_code integer,
    response_body text,
    expire_time timestamp without time zone NOT NULL,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'saas_idempotency_record_pkey'
    ) THEN
        ALTER TABLE public.saas_idempotency_record ADD CONSTRAINT saas_idempotency_record_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_saas_idempotency_key
    ON public.saas_idempotency_record USING btree (tenant_id, user_id, idem_key) WHERE (deleted = 0);

COMMENT ON TABLE public.saas_idempotency_record IS '关键写接口幂等记录（Redis 24h 之外的 DB 兜底）';
COMMENT ON COLUMN public.saas_idempotency_record.idem_key IS '幂等键：请求头 X-Request-Id 或 Idempotency-Key';
COMMENT ON COLUMN public.saas_idempotency_record.user_id IS '发起请求的后台用户编号；匿名按 0';
COMMENT ON COLUMN public.saas_idempotency_record.method IS '请求方法（POST / PUT / DELETE）';
COMMENT ON COLUMN public.saas_idempotency_record.path IS '请求业务路径';
COMMENT ON COLUMN public.saas_idempotency_record.body_hash IS '请求体 SHA-256 哈希；同 key 不同哈希拒绝';
COMMENT ON COLUMN public.saas_idempotency_record.response_code IS '成功响应业务码（0）';
COMMENT ON COLUMN public.saas_idempotency_record.response_body IS '成功响应 JSON 原文（截断 256KB 内回放）';
COMMENT ON COLUMN public.saas_idempotency_record.expire_time IS '记录过期时间；过期后同 key 可重新写入';

-- 4.11) 1.0.12 AI 能力配置（与 migrations/1.0.12.sql 同构，幂等）
CREATE TABLE IF NOT EXISTS public.ai_capability_config (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    capability character varying(16) NOT NULL,
    provider character varying(32),
    base_url character varying(255),
    api_key character varying(512),
    model character varying(96),
    timeout_ms integer DEFAULT 30000 NOT NULL,
    enabled boolean DEFAULT false NOT NULL,
    extra_json text,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'ai_capability_config_pkey'
    ) THEN
        ALTER TABLE public.ai_capability_config ADD CONSTRAINT ai_capability_config_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_capability_tenant
    ON public.ai_capability_config USING btree (tenant_id, capability) WHERE (deleted = 0);

COMMENT ON TABLE public.ai_capability_config IS 'AI 能力配置（llm 大模型 / asr 语音转写 / ocr 票据识别）';
COMMENT ON COLUMN public.ai_capability_config.capability IS '能力键：llm / asr / ocr';
COMMENT ON COLUMN public.ai_capability_config.provider IS '厂商 / 部署方式（llm: openai/ollama/custom；asr: sherpa_onnx/openai；ocr: rapidocr/vision_llm/openai）';
COMMENT ON COLUMN public.ai_capability_config.base_url IS '服务地址（http:// 或 https:// 开头）';
COMMENT ON COLUMN public.ai_capability_config.api_key IS '接口密钥；接口只返回末位掩码，绝不整串外发';
COMMENT ON COLUMN public.ai_capability_config.model IS '模型名（本地模型填启动时的完整模型标识）';
COMMENT ON COLUMN public.ai_capability_config.timeout_ms IS '调用超时毫秒（1000~120000）';
COMMENT ON COLUMN public.ai_capability_config.enabled IS '是否启用；未启用对应 AI 功能明确提示不可用';
COMMENT ON COLUMN public.ai_capability_config.extra_json IS '附加配置 JSON（llm 可填 inputPricePer1k / outputPricePer1k 单价，元/千 token）';
COMMENT ON COLUMN public.ai_capability_config.remark IS '备注';

-- 4.10) 1.0.13 专业增强字段（与 migrations/1.0.13.sql 同构，幂等）
DO $$
BEGIN
    IF to_regclass('public.plan_room') IS NOT NULL THEN
        ALTER TABLE public.plan_room ADD COLUMN IF NOT EXISTS room_type character varying(32);
        COMMENT ON COLUMN public.plan_room.room_type IS '房间功能类型 key：living/dining/kitchen/bedroom/bathroom/study/closet/balcony/corridor/office/meeting/reception/other；空表示未设置';
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.plan_item') IS NOT NULL THEN
        ALTER TABLE public.plan_item ADD COLUMN IF NOT EXISTS params_json jsonb;
        COMMENT ON COLUMN public.plan_item.params_json IS '点位级专业参数 JSON（照度/WiFi 参数覆盖）；必须走 JsonbTypeHandler，空对象 {} 表示清空参数覆盖';
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.plan_main') IS NOT NULL THEN
        ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS analysis_json jsonb;
        COMMENT ON COLUMN public.plan_main.analysis_json IS '方案级分析元数据 JSON，如 {"circuits":{"<floorplanId>":[...]},"dimensions":{"<floorplanId>":[...]}}；必须走 JsonbTypeHandler';
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.prd_product') IS NOT NULL THEN
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS light_flux_lm integer;
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS power_w numeric(10,2);
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS beam_angle_deg integer;
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS color_temp_k integer;
        COMMENT ON COLUMN public.prd_product.light_flux_lm IS '灯具光通量（流明 lm），设计器照度模拟默认带入；空表示未配置';
        COMMENT ON COLUMN public.prd_product.power_w IS '灯具额定功率（W，两位小数）；空表示未配置';
        COMMENT ON COLUMN public.prd_product.beam_angle_deg IS '光束角（度），0-180；空表示未配置';
        COMMENT ON COLUMN public.prd_product.color_temp_k IS '色温（K）；空表示未配置';
    END IF;
END $$;

-- 4.12) 1.0.14 3D 空间包能力（与 migrations/1.0.14.sql 同构，幂等）

CREATE TABLE IF NOT EXISTS public.iot_space_package (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    project_id bigint,
    instance_id bigint,
    package_id character varying(64) NOT NULL,
    version character varying(32) NOT NULL,
    schema_version character varying(16),
    kind character varying(16),
    title character varying(128),
    units character varying(16),
    coordinate_system character varying(32),
    scale_mode character varying(16),
    min_ha_version character varying(16),
    storage_root character varying(255),
    bundle_sha256 char(64),
    bundle_bytes bigint,
    file_count integer,
    stats_json jsonb,
    manifest_json jsonb,
    status smallint DEFAULT 1 NOT NULL,
    revision integer NOT NULL DEFAULT 0,
    imported_at timestamp without time zone,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'iot_space_package_pkey'
    ) THEN
        ALTER TABLE public.iot_space_package ADD CONSTRAINT iot_space_package_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_iot_space_package_pkg
    ON public.iot_space_package USING btree (tenant_id, package_id, version);

CREATE INDEX IF NOT EXISTS idx_iot_space_package_project
    ON public.iot_space_package USING btree (tenant_id, project_id) WHERE (deleted = 0);

CREATE INDEX IF NOT EXISTS idx_iot_space_package_instance
    ON public.iot_space_package USING btree (tenant_id, instance_id) WHERE (deleted = 0);

COMMENT ON TABLE public.iot_space_package IS '3D 空间包：manifest / stats / 整包哈希与存储目录快照';
COMMENT ON COLUMN public.iot_space_package.package_id IS '包业务标识（manifest.package_id，对外字段名 packageKey）';
COMMENT ON COLUMN public.iot_space_package.version IS '包版本（semver 风格）';
COMMENT ON COLUMN public.iot_space_package.storage_root IS '相对租户/包目录的存储根（{root}/{tenantId}/{packageDbId}/），不含包二进制入库';
COMMENT ON COLUMN public.iot_space_package.bundle_sha256 IS '上传 zip 字节的 SHA-256；导出时经 X-Bundle-Sha256 响应头回传';
COMMENT ON COLUMN public.iot_space_package.stats_json IS '包统计 JSON（对象/房间/分区/场景/模型计数等），必须走 JsonbTypeHandler';
COMMENT ON COLUMN public.iot_space_package.manifest_json IS '包 manifest 原文 JSON，必须走 JsonbTypeHandler';
COMMENT ON COLUMN public.iot_space_package.status IS '1=正常 0=停用';
COMMENT ON COLUMN public.iot_space_package.revision IS '包乐观锁版本号，随更新递增';

CREATE TABLE IF NOT EXISTS public.iot_space_object_binding (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    package_id bigint NOT NULL,
    object_id character varying(64) NOT NULL,
    device_uid character varying(64),
    device_id bigint,
    instance_id bigint,
    entity_id character varying(128),
    domain character varying(32),
    friendly_name character varying(128),
    match_level character varying(16),
    confidence numeric(5,2),
    gaps_json jsonb,
    source character varying(16),
    bind_status smallint DEFAULT 1 NOT NULL,
    revision integer NOT NULL DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'iot_space_object_binding_pkey'
    ) THEN
        ALTER TABLE public.iot_space_object_binding ADD CONSTRAINT iot_space_object_binding_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_iot_space_object_binding_obj
    ON public.iot_space_object_binding USING btree (package_id, object_id);

CREATE INDEX IF NOT EXISTS idx_iot_space_object_binding_device
    ON public.iot_space_object_binding USING btree (tenant_id, device_id) WHERE (deleted = 0);

CREATE INDEX IF NOT EXISTS idx_iot_space_object_binding_status
    ON public.iot_space_object_binding USING btree (package_id, bind_status);

COMMENT ON TABLE public.iot_space_object_binding IS '空间对象 → HA 设备绑定（提案/保存/解绑；解绑删除行）';
COMMENT ON COLUMN public.iot_space_object_binding.package_id IS '所属空间包 iot_space_package.id';
COMMENT ON COLUMN public.iot_space_object_binding.object_id IS '包内对象标识（manifest.objects[].object_id）';
COMMENT ON COLUMN public.iot_space_object_binding.device_uid IS '对象声明的设备 UID（包内唯一）';
COMMENT ON COLUMN public.iot_space_object_binding.device_id IS '绑定的本地设备 iot_device.id';
COMMENT ON COLUMN public.iot_space_object_binding.instance_id IS '绑定设备所属 HA 实例';
COMMENT ON COLUMN public.iot_space_object_binding.entity_id IS 'HA 实体 ID';
COMMENT ON COLUMN public.iot_space_object_binding.match_level IS '匹配级别：exact / uid / name / none';
COMMENT ON COLUMN public.iot_space_object_binding.confidence IS '匹配置信度 0.00~1.00';
COMMENT ON COLUMN public.iot_space_object_binding.gaps_json IS '候选差距说明 JSON，必须走 JsonbTypeHandler';
COMMENT ON COLUMN public.iot_space_object_binding.source IS 'manual=手动绑定 auto=自动提案绑定';
COMMENT ON COLUMN public.iot_space_object_binding.bind_status IS '1=已绑 0=未绑（解绑删除行）';
COMMENT ON COLUMN public.iot_space_object_binding.revision IS '绑定乐观锁版本号，每次写入 +1';

CREATE TABLE IF NOT EXISTS public.iot_space_object_transform (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    package_id bigint NOT NULL,
    object_id character varying(64) NOT NULL,
    anchor_x numeric(12,3),
    anchor_y numeric(12,3),
    anchor_z numeric(12,3),
    rot_x numeric(10,3) DEFAULT 0,
    rot_y numeric(10,3) DEFAULT 0,
    rot_z numeric(10,3) DEFAULT 0,
    scale_x numeric(10,3) DEFAULT 1,
    scale_y numeric(10,3) DEFAULT 1,
    scale_z numeric(10,3) DEFAULT 1,
    source character varying(16) DEFAULT 'override',
    revision integer NOT NULL DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'iot_space_object_transform_pkey'
    ) THEN
        ALTER TABLE public.iot_space_object_transform ADD CONSTRAINT iot_space_object_transform_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_iot_space_object_transform_obj
    ON public.iot_space_object_transform USING btree (package_id, object_id);

COMMENT ON TABLE public.iot_space_object_transform IS '空间对象位姿/缩放覆盖行；transform 表只存覆盖，未覆盖项从 manifest 动态计算';
COMMENT ON COLUMN public.iot_space_object_transform.anchor_x IS '锚点 X（米）';
COMMENT ON COLUMN public.iot_space_object_transform.anchor_y IS '锚点 Y（米）';
COMMENT ON COLUMN public.iot_space_object_transform.anchor_z IS '锚点 Z（米）';
COMMENT ON COLUMN public.iot_space_object_transform.rot_x IS '绕 X 轴旋转角（度）';
COMMENT ON COLUMN public.iot_space_object_transform.rot_y IS '绕 Y 轴旋转角（度）';
COMMENT ON COLUMN public.iot_space_object_transform.rot_z IS '绕 Z 轴旋转角（度）';
COMMENT ON COLUMN public.iot_space_object_transform.scale_x IS 'X 缩放系数';
COMMENT ON COLUMN public.iot_space_object_transform.scale_y IS 'Y 缩放系数';
COMMENT ON COLUMN public.iot_space_object_transform.scale_z IS 'Z 缩放系数';
COMMENT ON COLUMN public.iot_space_object_transform.source IS 'override=人工覆盖；manifest=来自包默认值（不落库）';
COMMENT ON COLUMN public.iot_space_object_transform.revision IS '变换乐观锁版本号，每次写入 +1';

CREATE TABLE IF NOT EXISTS public.iot_space_scene_binding (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    package_id bigint NOT NULL,
    scene_key character varying(64) NOT NULL,
    scene_id bigint,
    native_entity_id character varying(128),
    name character varying(128),
    action_count integer,
    revision integer NOT NULL DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'iot_space_scene_binding_pkey'
    ) THEN
        ALTER TABLE public.iot_space_scene_binding ADD CONSTRAINT iot_space_scene_binding_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_iot_space_scene_binding_scene
    ON public.iot_space_scene_binding USING btree (package_id, scene_key);

CREATE INDEX IF NOT EXISTS idx_iot_space_scene_binding_scene_id
    ON public.iot_space_scene_binding USING btree (scene_id);

COMMENT ON TABLE public.iot_space_scene_binding IS '空间场景 → HA 原生实体 / 本地场景绑定';
COMMENT ON COLUMN public.iot_space_scene_binding.package_id IS '所属空间包 iot_space_package.id';
COMMENT ON COLUMN public.iot_space_scene_binding.scene_key IS '包内场景标识（manifest.scenes[].scene_key）';
COMMENT ON COLUMN public.iot_space_scene_binding.scene_id IS '绑定的本地场景 iot_scene.id';
COMMENT ON COLUMN public.iot_space_scene_binding.native_entity_id IS 'HA 原生场景实体 ID（scene.xxx），为空表示未绑原生';
COMMENT ON COLUMN public.iot_space_scene_binding.name IS '场景显示名（冗余自 manifest）';
COMMENT ON COLUMN public.iot_space_scene_binding.action_count IS '场景动作条数（冗余自 manifest）';
COMMENT ON COLUMN public.iot_space_scene_binding.revision IS '场景绑定乐观锁版本号，每次写入 +1';

-- ===== 1.0.18 产品中心增强（与 migrations/1.0.18.sql 同步） =====

-- =============================================================================
-- 1.0.18 增量迁移（幂等，可被 deploy/local/up.sh 用 psql -v ON_ERROR_STOP=1 重复执行）
--
-- 覆盖项：
--   1) prd_product 增 series_id / pinyin / pinyin_abbr
--   2) prd_series 产品系列
--   3) prd_product_spec 结构化规格参数行
--   4) prd_product_bundle_item 套餐组合明细
--   5) prd_price_change_log 批量改价审计
-- 表数量 226 -> 230；全部 ADD COLUMN IF NOT EXISTS / CREATE TABLE IF NOT EXISTS。
-- =============================================================================

ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS series_id bigint;
ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS pinyin character varying(128);
ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS pinyin_abbr character varying(64);

CREATE INDEX IF NOT EXISTS idx_prd_product_series
    ON public.prd_product USING btree (tenant_id, series_id) WHERE (deleted = 0);
CREATE INDEX IF NOT EXISTS idx_prd_product_pinyin
    ON public.prd_product USING btree (tenant_id, pinyin) WHERE (deleted = 0);
CREATE INDEX IF NOT EXISTS idx_prd_product_pinyin_abbr
    ON public.prd_product USING btree (tenant_id, pinyin_abbr) WHERE (deleted = 0);

COMMENT ON COLUMN public.prd_product.series_id IS '所属产品系列 prd_series.id；空表示未归类';
COMMENT ON COLUMN public.prd_product.pinyin IS '名称全拼（小写，无空格），用于拼音检索';
COMMENT ON COLUMN public.prd_product.pinyin_abbr IS '名称拼音首字母（小写），用于首字母检索';

-- -------------------- 产品系列 --------------------

CREATE TABLE IF NOT EXISTS public.prd_series (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    parent_id bigint DEFAULT 0 NOT NULL,
    name character varying(64) NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prd_series_pkey') THEN
        ALTER TABLE public.prd_series ADD CONSTRAINT prd_series_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_prd_series_parent
    ON public.prd_series USING btree (tenant_id, parent_id) WHERE (deleted = 0);

COMMENT ON TABLE public.prd_series IS '产品系列（支持父子级，用于按系列选品与归并）';
COMMENT ON COLUMN public.prd_series.status IS '0 启用 1 停用';

-- -------------------- 结构化规格参数行 --------------------

CREATE TABLE IF NOT EXISTS public.prd_product_spec (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    product_id bigint NOT NULL,
    spec_name character varying(64) NOT NULL,
    spec_value character varying(255),
    unit character varying(16),
    sort integer DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prd_product_spec_pkey') THEN
        ALTER TABLE public.prd_product_spec ADD CONSTRAINT prd_product_spec_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_prd_product_spec_item
    ON public.prd_product_spec USING btree (tenant_id, product_id, spec_name)
    WHERE (deleted = 0);

COMMENT ON TABLE public.prd_product_spec IS '产品结构化规格参数行（按产品维护，保存时整表替换）';

-- -------------------- 套餐组合明细 --------------------

CREATE TABLE IF NOT EXISTS public.prd_product_bundle_item (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    package_product_id bigint NOT NULL,
    item_product_id bigint NOT NULL,
    quantity numeric(12,2) DEFAULT 1 NOT NULL,
    discount_rate numeric(5,2) DEFAULT 100 NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prd_product_bundle_item_pkey') THEN
        ALTER TABLE public.prd_product_bundle_item ADD CONSTRAINT prd_product_bundle_item_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_prd_product_bundle_item
    ON public.prd_product_bundle_item USING btree (tenant_id, package_product_id, item_product_id)
    WHERE (deleted = 0);

COMMENT ON TABLE public.prd_product_bundle_item IS '套餐产品明细：子品 + 数量 + 折扣率（100=原价）';
COMMENT ON COLUMN public.prd_product_bundle_item.discount_rate IS '子品折扣率百分比（100 表示原价，0.01~100）';

-- -------------------- 批量改价审计 --------------------

CREATE TABLE IF NOT EXISTS public.prd_price_change_log (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    batch_id character varying(64) NOT NULL,
    product_id bigint NOT NULL,
    product_name character varying(128),
    price_field character varying(32) NOT NULL,
    old_value numeric(12,2),
    new_value numeric(12,2),
    adjust_mode character varying(16),
    adjust_value numeric(12,2),
    operator character varying(64) DEFAULT ''::character varying,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prd_price_change_log_pkey') THEN
        ALTER TABLE public.prd_price_change_log ADD CONSTRAINT prd_price_change_log_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_prd_price_change_log_product
    ON public.prd_price_change_log USING btree (tenant_id, product_id, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_prd_price_change_log_batch
    ON public.prd_price_change_log USING btree (tenant_id, batch_id);

COMMENT ON TABLE public.prd_price_change_log IS '产品批量改价审计：每产品每字段一行前后值';-- v1.0.19 智能接待与客户旅程：接待登记 / 需求确认单 / 接待转写
-- 表数量 230 -> 233；全部使用 IF NOT EXISTS，可重复执行。

CREATE TABLE IF NOT EXISTS public.crm_reception (
    id bigint NOT NULL,
    reception_no character varying(32),
    customer_id bigint,
    customer_name character varying(64) NOT NULL,
    mobile character varying(32),
    source character varying(32),
    status integer DEFAULT 0 NOT NULL,
    budget_min numeric(12,2),
    budget_max numeric(12,2),
    house_type character varying(64),
    area_sqm numeric(10,2),
    decision_maker character varying(64),
    demand character varying(1000),
    priority integer DEFAULT 1 NOT NULL,
    owner_user_id bigint,
    dept_id bigint,
    next_action character varying(255),
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_reception_pkey') THEN
        ALTER TABLE public.crm_reception ADD CONSTRAINT crm_reception_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_crm_reception_tenant_status
    ON public.crm_reception USING btree (tenant_id, status, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_crm_reception_customer
    ON public.crm_reception USING btree (tenant_id, customer_id);
CREATE INDEX IF NOT EXISTS idx_crm_reception_dept
    ON public.crm_reception USING btree (tenant_id, dept_id, owner_user_id);

COMMENT ON TABLE public.crm_reception IS '智能接待登记：到店/来电/线上接待与跟进状态';
COMMENT ON COLUMN public.crm_reception.status IS '0待跟进 1跟进中 2已转方案 3已成交 4已流失';

CREATE TABLE IF NOT EXISTS public.crm_requirement (
    id bigint NOT NULL,
    reception_id bigint NOT NULL,
    customer_id bigint,
    budget_min numeric(12,2),
    budget_max numeric(12,2),
    house_type character varying(64),
    rooms character varying(100),
    area_sqm numeric(10,2),
    style_pref character varying(100),
    smart_focus character varying(500),
    pain_points character varying(1000),
    decision_maker character varying(64),
    decision_role character varying(64),
    timeline character varying(100),
    must_have character varying(1000),
    exclude_items character varying(1000),
    confirm_status integer DEFAULT 0 NOT NULL,
    confirmed_time timestamp without time zone,
    confirmed_by bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_requirement_pkey') THEN
        ALTER TABLE public.crm_requirement ADD CONSTRAINT crm_requirement_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_crm_requirement_reception
    ON public.crm_requirement USING btree (tenant_id, reception_id) WHERE deleted = 0;

COMMENT ON TABLE public.crm_requirement IS '接待需求确认单：预算/户型/偏好/决策人与确认状态';
COMMENT ON COLUMN public.crm_requirement.confirm_status IS '0草稿 1已确认 2已作废';

CREATE TABLE IF NOT EXISTS public.crm_reception_transcript (
    id bigint NOT NULL,
    reception_id bigint NOT NULL,
    provider character varying(32),
    audio_name character varying(255),
    audio_url character varying(500),
    transcript text,
    edited_transcript text,
    summary character varying(1000),
    status integer DEFAULT 0 NOT NULL,
    error_msg character varying(500),
    duration_sec integer,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_reception_transcript_pkey') THEN
        ALTER TABLE public.crm_reception_transcript ADD CONSTRAINT crm_reception_transcript_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_crm_reception_transcript_reception
    ON public.crm_reception_transcript USING btree (tenant_id, reception_id, create_time DESC);

COMMENT ON TABLE public.crm_reception_transcript IS '接待语音转写：原始转写、人工校对稿与摘要';
COMMENT ON COLUMN public.crm_reception_transcript.status IS '0待校对 1已校对 2转写失败待手工录入';

-- 菜单：客户管理 -> 接待工作台（复用客户管理板块与基础权限，幂等）
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 907200, '接待工作台', 'saas:customer:query', 2, 4, 900100, 'reception', 'ep:chat-dot-round',
    'saas/reception/index', 'SaasReception',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 907200);

INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, v.role_id, 907200, '1', now(), '1', now(), 0, 0
FROM (VALUES (997200, 1), (997201, 2)) AS v(id, role_id)
WHERE NOT EXISTS (
    SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = v.role_id AND rm.menu_id = 907200
);

UPDATE public.system_menu SET deleted = 0, visible = true, update_time = now()
WHERE id = 907200 AND deleted = 1;
-- v1.0.20 接待复盘 / 销售提成 / 票据 OCR 辅助入账
-- 表数量 233 -> 238；全部使用 IF NOT EXISTS，可重复执行。

CREATE TABLE IF NOT EXISTS public.crm_reception_review (
    id bigint NOT NULL,
    reception_id bigint NOT NULL,
    outcome integer DEFAULT 0 NOT NULL,
    reason character varying(500),
    competitor character varying(255),
    summary character varying(1000),
    improvement character varying(1000),
    next_task character varying(500),
    next_task_due timestamp without time zone,
    task_status integer DEFAULT 0 NOT NULL,
    completed_time timestamp without time zone,
    owner_user_id bigint,
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_reception_review_pkey') THEN ALTER TABLE public.crm_reception_review ADD CONSTRAINT crm_reception_review_pkey PRIMARY KEY (id); END IF; END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_crm_reception_review_reception ON public.crm_reception_review USING btree (tenant_id, reception_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_crm_reception_review_dept ON public.crm_reception_review USING btree (tenant_id, dept_id, task_status);
COMMENT ON TABLE public.crm_reception_review IS '接待复盘记录与跟进任务';
COMMENT ON COLUMN public.crm_reception_review.outcome IS '0未成单 1成单';
COMMENT ON COLUMN public.crm_reception_review.task_status IS '0待执行 1已完成';

CREATE TABLE IF NOT EXISTS public.sal_commission_rule (
    id bigint NOT NULL,
    name character varying(100) NOT NULL,
    biz_type integer DEFAULT 1 NOT NULL,
    rate numeric(7,2) DEFAULT 0 NOT NULL,
    min_amount numeric(14,2),
    max_amount numeric(14,2),
    status integer DEFAULT 1 NOT NULL,
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'sal_commission_rule_pkey') THEN ALTER TABLE public.sal_commission_rule ADD CONSTRAINT sal_commission_rule_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_sal_commission_rule_dept ON public.sal_commission_rule USING btree (tenant_id, dept_id, status);
COMMENT ON TABLE public.sal_commission_rule IS '销售提成规则';
COMMENT ON COLUMN public.sal_commission_rule.biz_type IS '1已签合同';
COMMENT ON COLUMN public.sal_commission_rule.rate IS '提成比例（百分比，5 表示 5%）';

CREATE TABLE IF NOT EXISTS public.sal_commission_settlement (
    id bigint NOT NULL,
    batch_no character varying(40) NOT NULL,
    rule_id bigint,
    rule_name character varying(100),
    period_start timestamp without time zone,
    period_end timestamp without time zone,
    item_count integer DEFAULT 0 NOT NULL,
    total_base numeric(14,2) DEFAULT 0 NOT NULL,
    total_commission numeric(14,2) DEFAULT 0 NOT NULL,
    status integer DEFAULT 0 NOT NULL,
    confirmed_time timestamp without time zone,
    confirmed_by bigint,
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'sal_commission_settlement_pkey') THEN ALTER TABLE public.sal_commission_settlement ADD CONSTRAINT sal_commission_settlement_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_sal_commission_settlement_dept ON public.sal_commission_settlement USING btree (tenant_id, dept_id, status);
COMMENT ON TABLE public.sal_commission_settlement IS '销售提成结算批次';
COMMENT ON COLUMN public.sal_commission_settlement.status IS '0草稿 1已确认';

CREATE TABLE IF NOT EXISTS public.sal_commission_item (
    id bigint NOT NULL,
    settlement_id bigint NOT NULL,
    biz_type integer DEFAULT 1 NOT NULL,
    biz_id bigint,
    biz_no character varying(64),
    customer_id bigint,
    customer_name character varying(128),
    base_amount numeric(14,2) DEFAULT 0 NOT NULL,
    rate numeric(7,2) DEFAULT 0 NOT NULL,
    commission_amount numeric(14,2) DEFAULT 0 NOT NULL,
    owner_user_id bigint,
    biz_time timestamp without time zone,
    dept_id bigint,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'sal_commission_item_pkey') THEN ALTER TABLE public.sal_commission_item ADD CONSTRAINT sal_commission_item_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_sal_commission_item_settlement ON public.sal_commission_item USING btree (tenant_id, settlement_id);
COMMENT ON TABLE public.sal_commission_item IS '销售提成结算明细';

CREATE TABLE IF NOT EXISTS public.fin_ocr_record (
    id bigint NOT NULL,
    source_type integer DEFAULT 1 NOT NULL,
    file_url character varying(500),
    provider character varying(32),
    ocr_text text,
    extracted_json text,
    total_amount numeric(14,2),
    tax_amount numeric(14,2),
    invoice_no character varying(64),
    biz_type integer DEFAULT 2 NOT NULL,
    ocr_status integer DEFAULT 0 NOT NULL,
    confirm_status integer DEFAULT 0 NOT NULL,
    voucher_id bigint,
    error_msg character varying(500),
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fin_ocr_record_pkey') THEN ALTER TABLE public.fin_ocr_record ADD CONSTRAINT fin_ocr_record_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_fin_ocr_record_dept ON public.fin_ocr_record USING btree (tenant_id, dept_id, confirm_status);
COMMENT ON TABLE public.fin_ocr_record IS '票据 OCR 识别记录与人工确认入账';
COMMENT ON COLUMN public.fin_ocr_record.ocr_status IS '0待识别 1已识别 2识别失败待人工录入';
COMMENT ON COLUMN public.fin_ocr_record.confirm_status IS '0待确认 1已入账 2已作废';

-- 菜单：财务管理下新增「提成与票据」(id 905200)，复用 finance 权限
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 905200, '提成与票据', 'saas:finance:voucher:query', 2, 8,
    COALESCE((SELECT id FROM public.system_menu WHERE name = '财务管理' AND type = 1 AND deleted = 0 ORDER BY id LIMIT 1), 1894),
    'commission-ocr', 'ep:document-add', 'saas/finance/commissionOcr/index', 'SaasFinanceCommissionOcr',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 905200);
INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, v.role_id, 905200, '1', now(), '1', now(), 0, 0
FROM (VALUES (995200, 1), (995201, 2)) AS v(id, role_id)
WHERE NOT EXISTS (SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = v.role_id AND rm.menu_id = 905200);
UPDATE public.system_menu SET deleted = 0, visible = true, update_time = now() WHERE id = 905200 AND deleted = 1;
-- v1.0.21 水电交底 / 调试 / 验收 / 交付资料包
-- 表数量 238 -> 239；IF NOT EXISTS 可重复执行。
CREATE TABLE IF NOT EXISTS public.prj_delivery_check (
    id bigint NOT NULL,
    project_id bigint,
    project_name character varying(128),
    phase integer DEFAULT 1 NOT NULL,
    title character varying(200) NOT NULL,
    checklist_json text,
    status integer DEFAULT 0 NOT NULL,
    owner_user_id bigint,
    due_date timestamp without time zone,
    completed_time timestamp without time zone,
    file_urls character varying(1000),
    result character varying(500),
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prj_delivery_check_pkey') THEN ALTER TABLE public.prj_delivery_check ADD CONSTRAINT prj_delivery_check_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_prj_delivery_check_project ON public.prj_delivery_check USING btree (tenant_id, project_id, phase);
COMMENT ON TABLE public.prj_delivery_check IS '项目水电交底、调试、验收与交付资料清单';
COMMENT ON COLUMN public.prj_delivery_check.phase IS '1水电交底 2调试 3验收 4交付资料';
COMMENT ON COLUMN public.prj_delivery_check.checklist_json IS '检查项 JSON 数组 [{label,done}]';
COMMENT ON COLUMN public.prj_delivery_check.status IS '0待完成 1已完成';

INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 904200, '交付清单', 'saas:project:acceptance:query', 2, 9, 900500,
    'delivery', 'ep:finished', 'saas/project/delivery/index', 'SaasProjectDelivery',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 904200);
INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, v.role_id, 904200, '1', now(), '1', now(), 0, 0
FROM (VALUES (994200, 1), (994201, 2)) AS v(id, role_id)
WHERE NOT EXISTS (SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = v.role_id AND rm.menu_id = 904200);

-- ---- v1.0.22 ----
-- v1.0.22 获客活动与经营地图
-- 表数量 239 -> 240；IF NOT EXISTS 可重复执行。
CREATE TABLE IF NOT EXISTS public.mkt_campaign (
    id bigint NOT NULL,
    dept_id bigint,
    name character varying(200) NOT NULL,
    channel character varying(64),
    status integer DEFAULT 0 NOT NULL,
    budget numeric(12,2) DEFAULT 0,
    start_date date,
    end_date date,
    lead_count integer DEFAULT 0 NOT NULL,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'mkt_campaign_pkey') THEN ALTER TABLE public.mkt_campaign ADD CONSTRAINT mkt_campaign_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_mkt_campaign_dept ON public.mkt_campaign USING btree (tenant_id, dept_id, status);
COMMENT ON TABLE public.mkt_campaign IS '获客活动';
COMMENT ON COLUMN public.mkt_campaign.status IS '0草稿 1进行中 2已结束';
COMMENT ON COLUMN public.mkt_campaign.lead_count IS '累计线索数';

INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 900350, '获客活动', 'saas:customer:campaign:query', 2, 10, 900100,
    'campaigns', 'ep:promotion', 'saas/customer/campaign/index', 'SaasCustomerCampaign',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 900350);
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 900351, '获客活动修改', 'saas:customer:campaign:update', 3, 1, 900350,
    '', '', '', '', 0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 900351);
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 900352, '获客活动删除', 'saas:customer:campaign:delete', 3, 2, 900350,
    '', '', '', '', 0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 900352);
INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, v.role_id, v.menu_id, '1', now(), '1', now(), 0, 0
FROM (VALUES (995300, 1, 900350), (995301, 2, 900350), (995302, 1, 900351), (995303, 2, 900351), (995304, 1, 900352), (995305, 2, 900352)) AS v(id, role_id, menu_id)
WHERE NOT EXISTS (SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = v.role_id AND rm.menu_id = v.menu_id);


-- v1.0.25 全链路闭环：接待关联项目、对话会话归档标签、客户问答归档
-- 表数量 240 -> 241；全部使用 IF NOT EXISTS / 幂等守卫，可重复执行。

-- 1) 接待登记：可选关联项目（接待转方案/项目后回填，便于按项目追溯接待与语音）
ALTER TABLE public.crm_reception ADD COLUMN IF NOT EXISTS project_id bigint;
COMMENT ON COLUMN public.crm_reception.project_id IS '关联项目编号（可选，接待转项目后回填）';
CREATE INDEX IF NOT EXISTS idx_crm_reception_project
    ON public.crm_reception USING btree (tenant_id, project_id);

-- 2) 对话会话：绑定客户 / 项目 / 门店，历史会话可按客户或项目筛选
ALTER TABLE public.crm_agent_chat_session ADD COLUMN IF NOT EXISTS customer_id bigint;
ALTER TABLE public.crm_agent_chat_session ADD COLUMN IF NOT EXISTS project_id bigint;
ALTER TABLE public.crm_agent_chat_session ADD COLUMN IF NOT EXISTS dept_id bigint;
COMMENT ON COLUMN public.crm_agent_chat_session.customer_id IS '归档客户编号（可选）';
COMMENT ON COLUMN public.crm_agent_chat_session.project_id IS '归档项目编号（可选）';
COMMENT ON COLUMN public.crm_agent_chat_session.dept_id IS '所属门店编号（按客户/项目回填，便于数据范围收束）';
CREATE INDEX IF NOT EXISTS idx_agent_chat_session_customer
    ON public.crm_agent_chat_session USING btree (tenant_id, customer_id, last_time DESC);
CREATE INDEX IF NOT EXISTS idx_agent_chat_session_project
    ON public.crm_agent_chat_session USING btree (tenant_id, project_id, last_time DESC);

-- 3) 客户问答归档：站内 AI 助手 / MCP / 手工登记的问答沉淀到客户或项目，长期可见、可溯源
CREATE TABLE IF NOT EXISTS public.crm_qa_archive (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    customer_id bigint,
    project_id bigint,
    reception_id bigint,
    dept_id bigint,
    source character varying(16) DEFAULT 'manual'::character varying NOT NULL,
    session_id bigint,
    question character varying(2000) NOT NULL,
    answer text NOT NULL,
    refs jsonb,
    creator_id bigint,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_qa_archive_pkey') THEN
        ALTER TABLE public.crm_qa_archive ADD CONSTRAINT crm_qa_archive_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_crm_qa_archive_customer
    ON public.crm_qa_archive USING btree (tenant_id, customer_id, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_crm_qa_archive_project
    ON public.crm_qa_archive USING btree (tenant_id, project_id, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_crm_qa_archive_reception
    ON public.crm_qa_archive USING btree (tenant_id, reception_id, create_time DESC);

COMMENT ON TABLE public.crm_qa_archive IS '客户问答归档：站内助手 / MCP / 手工登记的问答记录，可按客户、项目、接待溯源';
COMMENT ON COLUMN public.crm_qa_archive.source IS 'chat站内助手 mcp外部Agent manual手工登记';
COMMENT ON COLUMN public.crm_qa_archive.refs IS '引用来源 JSON 数组 [{title,content,score}]';
COMMENT ON COLUMN public.crm_qa_archive.creator_id IS '归档创建人用户编号（MCP 为机器人账号）';
-- v1.1.8 需求确认单 → 方案设计器草稿联动
-- 表数量不变（241）；全部使用 IF NOT EXISTS / 幂等守卫，可重复执行。
ALTER TABLE public.crm_requirement ADD COLUMN IF NOT EXISTS plan_id bigint;
COMMENT ON COLUMN public.crm_requirement.plan_id IS '关联方案草稿 plan_main.id（需求确认后生成，可空；草稿被删除后可 force=true 重建并恢复）';
CREATE INDEX IF NOT EXISTS idx_crm_requirement_plan
    ON public.crm_requirement USING btree (tenant_id, plan_id)
    WHERE plan_id IS NOT NULL;

DO $$
BEGIN
    IF to_regclass('public.plan_main') IS NOT NULL THEN
        ALTER TABLE public.plan_main ALTER COLUMN description TYPE text;
    END IF;
END $$;

-- v1.2.0 方案页「AI 生成（调 A）」对接位（B-1）
-- 表数量不变（241）；全部使用 IF NOT EXISTS / 幂等守卫，可重复执行。
ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS ai_ext_plan_id character varying(64);
ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS ai_cover_url character varying(1024);
ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS ai_synced_at timestamp without time zone;
COMMENT ON COLUMN public.plan_main.ai_ext_plan_id IS 'A 侧（智能家居 AI 工作台）生成的方案 id（不透明字符串，跨端不解析；为空表示未对接）';
COMMENT ON COLUMN public.plan_main.ai_cover_url IS 'A 侧方案封面图链接（尽力从 A 方案详情读取；为空表示未返回）';
COMMENT ON COLUMN public.plan_main.ai_synced_at IS '最近一次与 A 侧 AI 方案对接同步的时间';

-- v1.2.5 通用能力补齐：客户丢单/跟进记录、应收台账、项目变更单、售后设备保修（表数量 241 → 244）
-- 与 backend/sql/migrations/1.2.5.sql 对齐；全部使用 IF NOT EXISTS / 幂等守卫，可重复执行。
-- 5) 菜单与超管授权：变更单（900650 起）、应收台账（901520 起）
-- 不含任何客户/伙伴身份数据；新表统一 tenant_id + 逻辑删除。

-- -------------------- 1) 客户丢单原因 + 跟进记录 --------------------

ALTER TABLE public.crm_customer ADD COLUMN IF NOT EXISTS lost_reason character varying(64);
ALTER TABLE public.crm_customer ADD COLUMN IF NOT EXISTS lost_note character varying(500);
ALTER TABLE public.crm_customer ADD COLUMN IF NOT EXISTS lost_time timestamp without time zone;
COMMENT ON COLUMN public.crm_customer.lost_reason IS '丢单/流失原因（通用枚举：price 价格 / competitor 竞品 / budget 预算 / delay 拖延 / no_need 无需求 / other 其他）';
COMMENT ON COLUMN public.crm_customer.lost_note IS '丢单补充说明';
COMMENT ON COLUMN public.crm_customer.lost_time IS '标记流失时间';

CREATE TABLE IF NOT EXISTS public.crm_follow_record (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    customer_id bigint NOT NULL,
    reception_id bigint,
    follow_type character varying(16) DEFAULT 'phone'::character varying NOT NULL,
    content text NOT NULL,
    next_follow_time timestamp without time zone,
    owner_id bigint,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_follow_record_pkey') THEN
        ALTER TABLE public.crm_follow_record ADD CONSTRAINT crm_follow_record_pkey PRIMARY KEY (id);
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_crm_follow_record_customer
    ON public.crm_follow_record USING btree (tenant_id, customer_id, deleted);
CREATE INDEX IF NOT EXISTS idx_crm_follow_record_next
    ON public.crm_follow_record USING btree (tenant_id, next_follow_time, deleted);
COMMENT ON TABLE public.crm_follow_record IS '客户跟进记录（每次沟通留痕，可回填客户最近/下次跟进时间）';
COMMENT ON COLUMN public.crm_follow_record.customer_id IS '客户 crm_customer.id';
COMMENT ON COLUMN public.crm_follow_record.reception_id IS '关联接待 crm_reception.id（可空）';
COMMENT ON COLUMN public.crm_follow_record.follow_type IS '跟进方式：phone 电话 / wechat 微信 / visit 到店/上门 / other 其他';
COMMENT ON COLUMN public.crm_follow_record.content IS '跟进内容';
COMMENT ON COLUMN public.crm_follow_record.next_follow_time IS '下次跟进时间（超期未跟进提醒依据）';
COMMENT ON COLUMN public.crm_follow_record.owner_id IS '跟进人（默认当前登录人）';

-- -------------------- 2) 应收台账 --------------------

CREATE TABLE IF NOT EXISTS public.fin_receivable_plan (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    customer_id bigint,
    project_id bigint,
    contract_id bigint,
    stage character varying(16) DEFAULT 'other'::character varying NOT NULL,
    plan_name character varying(128) NOT NULL,
    amount numeric(12,2) NOT NULL DEFAULT 0,
    received_amount numeric(12,2) NOT NULL DEFAULT 0,
    due_date date,
    receive_time timestamp without time zone,
    status smallint NOT NULL DEFAULT 1,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fin_receivable_plan_pkey') THEN
        ALTER TABLE public.fin_receivable_plan ADD CONSTRAINT fin_receivable_plan_pkey PRIMARY KEY (id);
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_fin_receivable_plan_project
    ON public.fin_receivable_plan USING btree (tenant_id, project_id, deleted);
CREATE INDEX IF NOT EXISTS idx_fin_receivable_plan_due
    ON public.fin_receivable_plan USING btree (tenant_id, status, due_date, deleted);
COMMENT ON TABLE public.fin_receivable_plan IS '应收台账（合同/项目收款节点计划：定金/进度款/尾款，支持收款登记与账龄）';
COMMENT ON COLUMN public.fin_receivable_plan.stage IS '收款节点：deposit 定金 / progress 进度款 / final 尾款 / other 其他';
COMMENT ON COLUMN public.fin_receivable_plan.plan_name IS '应收节点名称';
COMMENT ON COLUMN public.fin_receivable_plan.amount IS '应收金额';
COMMENT ON COLUMN public.fin_receivable_plan.received_amount IS '已收金额';
COMMENT ON COLUMN public.fin_receivable_plan.due_date IS '应收日期（账龄与逾期计算基准）';
COMMENT ON COLUMN public.fin_receivable_plan.status IS '状态：1 待收 2 部分收款 3 已收清 4 已取消';

-- -------------------- 3) 项目变更单 --------------------

CREATE TABLE IF NOT EXISTS public.prj_change_order (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    project_id bigint NOT NULL,
    change_no character varying(32),
    title character varying(128) NOT NULL,
    change_type character varying(16) DEFAULT 'add'::character varying NOT NULL,
    amount numeric(12,2) NOT NULL DEFAULT 0,
    description text,
    items_json jsonb DEFAULT '[]'::jsonb,
    status smallint NOT NULL DEFAULT 1,
    confirm_remark character varying(500),
    confirm_time timestamp without time zone,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prj_change_order_pkey') THEN
        ALTER TABLE public.prj_change_order ADD CONSTRAINT prj_change_order_pkey PRIMARY KEY (id);
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_prj_change_order_project
    ON public.prj_change_order USING btree (tenant_id, project_id, deleted);
COMMENT ON TABLE public.prj_change_order IS '项目变更单（增项/减项/换品牌/其他现场变更，带金额与客户确认留痕）';
COMMENT ON COLUMN public.prj_change_order.change_type IS '变更类型：add 增项 / reduce 减项 / brand 换品牌 / other 其他';
COMMENT ON COLUMN public.prj_change_order.amount IS '变更金额（增项为正，减项可为负）';
COMMENT ON COLUMN public.prj_change_order.items_json IS '变更明细 JSON 数组（name/oldModel/newModel/qty/amount/remark）';
COMMENT ON COLUMN public.prj_change_order.status IS '状态：1 草稿 2 待客户确认 3 已确认 4 已拒绝 5 已取消';

-- -------------------- 4) 售后工单挂设备/保修 --------------------

ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS product_id bigint;
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS sn character varying(128);
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS device_model character varying(128);
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS install_location character varying(128);
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS warranty_end_date date;
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS is_second_visit boolean DEFAULT false NOT NULL;
COMMENT ON COLUMN public.crm_aftersale.product_id IS '涉及产品 prd_product.id（可空）';
COMMENT ON COLUMN public.crm_aftersale.sn IS '设备序列号/SN（可空）';
COMMENT ON COLUMN public.crm_aftersale.device_model IS '设备型号快照';
COMMENT ON COLUMN public.crm_aftersale.install_location IS '安装位置（房间/点位）';
COMMENT ON COLUMN public.crm_aftersale.warranty_end_date IS '保修截止日（到期前可提示；为空表示未知）';
COMMENT ON COLUMN public.crm_aftersale.is_second_visit IS '是否二次上门';
