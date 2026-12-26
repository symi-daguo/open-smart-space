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