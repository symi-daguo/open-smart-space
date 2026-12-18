package cn.iocoder.yudao.module.infra.dal.mysql.file;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.file.FilePageReqVO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文件操作 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface FileMapper extends BaseMapperX<FileDO> {

    default PageResult<FileDO> selectPage(FilePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<FileDO>()
                .likeIfPresent(FileDO::getPath, reqVO.getPath())
                .likeIfPresent(FileDO::getType, reqVO.getType())
                .betweenIfPresent(FileDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(FileDO::getId));
    }

    default FileDO selectLatestByConfigIdAndPath(Long configId, String path) {
        return selectLastOne(new LambdaQueryWrapperX<FileDO>()
                .eq(FileDO::getConfigId, configId)
                .eq(FileDO::getPath, path)
                .orderByAsc(FileDO::getId));
    }

    /**
     * 按访问地址反查文件记录（追加，电子合同模块用）
     *
     * 用途：业务侧只拿到 URL（FileApi.createFile 只回 URL），但要把文件读回来
     * 重新解析（合同模板 PDF 填充、印章图叠加）时必须知道 configId + path，
     * 而这两个只有 infra_file 里才有。
     *
     * 为什么不直接 HTTP 拉自己的 URL：本地存储的域名叫 localhost，多机部署、
     * 反向代理改了 host 之后自己拉自己会失败，而且多一跳网络 IO。
     *
     * url 在 infra_file 里没有唯一索引（同一份内容重传会生成不同 url，理论上不重），
     * 这里取最后一条，避免历史脏数据把查询变成 selectOne 报错。
     */
    default FileDO selectByUrl(String url) {
        return selectLastOne(new LambdaQueryWrapperX<FileDO>()
                .eq(FileDO::getUrl, url)
                .orderByDesc(FileDO::getId));
    }

}
