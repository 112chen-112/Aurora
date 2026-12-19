package com.quanxiaoha.xiaohashu.search.canal;

import com.alibaba.otter.canal.client.CanalConnector;
import com.alibaba.otter.canal.client.CanalConnectors;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.util.Objects;

@Component
public class CanalClient implements DisposableBean
{
    @Resource
    private CanalProperties canalProperties;

    private CanalConnector canalConnector;


    @Bean
    public CanalConnector canalConnector()
    {
        String address = canalProperties.getAddress();
        String[] addressAddr = address.split(":");
        String host = addressAddr[0];
        int port = Integer.parseInt(addressAddr[1]);

        canalConnector = CanalConnectors.newSingleConnector(new InetSocketAddress(host,port),
                canalProperties.getDestination(),
                canalProperties.getUsername(),
                canalProperties.getPassword()
                );
        canalConnector.connect();
        canalConnector.subscribe(canalProperties.getSubscribe());
        canalConnector.rollback();

        return canalConnector;
    }


    @Override
    public void destroy() throws Exception {
        if(Objects.nonNull(canalConnector))
        {
            canalConnector.disconnect();
        }
    }
}
