# 官方镜像不带延迟消息插件，这里在构建时安装
# rabbitmq_delayed_message_exchange 让消息可以按 x-delay（毫秒）延迟投递
FROM rabbitmq:3.12.0-management

ARG PLUGIN_VERSION=3.12.0

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && curl -fsSL -o /opt/rabbitmq/plugins/rabbitmq_delayed_message_exchange-${PLUGIN_VERSION}.ez \
       https://github.com/rabbitmq/rabbitmq-delayed-message-exchange/releases/download/v${PLUGIN_VERSION}/rabbitmq_delayed_message_exchange-${PLUGIN_VERSION}.ez \
    && rabbitmq-plugins enable --offline rabbitmq_delayed_message_exchange

# 管理台：http://localhost:15672（账号密码由 docker/.env 的 RABBITMQ_USER / RABBITMQ_PASSWORD 决定）
