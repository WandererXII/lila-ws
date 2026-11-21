package lila.ws
package netty

import scala.concurrent.ExecutionContext

import com.typesafe.config.Config
import com.typesafe.scalalogging.Logger
import io.netty.bootstrap.ServerBootstrap
import io.netty.channel.Channel
import io.netty.channel.ChannelInitializer
import io.netty.channel.ChannelOption
import io.netty.channel.MultiThreadIoEventLoopGroup
import io.netty.channel.epoll.EpollIoHandler
import io.netty.channel.epoll.EpollServerSocketChannel
import io.netty.channel.nio.NioIoHandler
import io.netty.channel.socket.nio.NioServerSocketChannel
import io.netty.handler.codec.http._

final class NettyServer(
    clients: ClientSystem,
    router: Router,
    config: Config,
)(implicit ec: ExecutionContext) {

  private val logger = Logger(getClass)

  def start(): Unit = {

    logger.info("Start")

    val port     = config.getInt("http.port")
    val useEpoll = config.getBoolean("netty.useEpoll")

    val ioHandlerFactory =
      if (useEpoll) EpollIoHandler.newFactory()
      else NioIoHandler.newFactory()
    val bossGroup   = new MultiThreadIoEventLoopGroup(1, ioHandlerFactory)
    val workerGroup = new MultiThreadIoEventLoopGroup(ioHandlerFactory)

    val channelClz =
      if (useEpoll) classOf[EpollServerSocketChannel]
      else classOf[NioServerSocketChannel]

    try {
      val boot = new ServerBootstrap
      boot
        .group(bossGroup, workerGroup)
        .channel(channelClz)
        .childOption(ChannelOption.WRITE_BUFFER_WATER_MARK, ProtocolHandler.writeBufferWaterMark)
        .childHandler(new ChannelInitializer[Channel] {
          override def initChannel(ch: Channel): Unit = {
            val pipeline = ch.pipeline()
            pipeline.addLast(new HttpServerCodec)
            pipeline.addLast(new HttpObjectAggregator(4096))
            pipeline.addLast(new RequestHandler(router.apply))
            pipeline.addLast(new ProtocolHandler(clients))
            pipeline.addLast(new FrameHandler).unit
          }
        })

      val server = boot.bind(port).sync().channel()

      logger.info(s"Listening to $port")

      server.closeFuture().sync()

      logger.info(s"Closed $port")
    } finally {
      bossGroup.shutdownGracefully()
      workerGroup.shutdownGracefully().unit
    }

  }
}
