LocalRootProject / name := "lila-ws"

version := "2.0"

scalaVersion := "2.13.18"

lazy val root = (project in file("."))
  .enablePlugins(JavaAppPackaging)

val akkaVersion          = "2.6.21"
val kamonVersion         = "2.8.1"
val nettyVersion         = "4.2.19.Final"
val reactivemongoVersion = "1.1.0-RC22"

// for com.roundeights hasher
resolvers += "lila-maven" at "https://raw.githubusercontent.com/ornicar/lila-maven/master"

libraryDependencies ++= Seq(
  "org.reactivemongo" %% "reactivemongo"                % reactivemongoVersion,
  "org.reactivemongo" %% "reactivemongo-bson-api"       % reactivemongoVersion,
  "org.reactivemongo"  % "reactivemongo-shaded-native-linux-x86-64"  % reactivemongoVersion,
  "io.lettuce"         % "lettuce-core"                 % "7.9.0.RELEASE",
  "io.netty"           % "netty-handler"                % nettyVersion,
  "io.netty"           % "netty-codec-http"             % nettyVersion,
  "io.netty"           % "netty-transport-native-epoll" % nettyVersion classifier "linux-x86_64",
  "com.typesafe.akka" %% "akka-actor-typed"             % akkaVersion,
  "com.typesafe.akka" %% "akka-slf4j"                   % akkaVersion,
  "com.typesafe.scala-logging" %% "scala-logging"        % "3.9.6",
  "joda-time"                   % "joda-time"            % "2.15.0",
  "com.github.blemale"         %% "scaffeine"            % "5.3.0" % "compile",
  "ch.qos.logback"              % "logback-classic"      % "1.6.5",
  "com.typesafe.play"          %% "play-json"            % "2.10.8",
  "io.kamon"                   %% "kamon-core"           % kamonVersion,
  "io.kamon"                   %% "kamon-influxdb"       % kamonVersion,
  "io.kamon"                   %% "kamon-system-metrics" % kamonVersion,
  "com.softwaremill.macwire"   %% "macros"               % "2.6.7" % "provided",
  "com.roundeights"            %% "hasher"               % "1.2.1",
  "io.github.wandererxii"      %% "scalashogi"           % "14.0.0",
)

Compile / doc / sources                := Seq.empty
Compile / packageDoc / publishArtifact := false

Compile / run / javaOptions += "-Xmx128m"

scalacOptions ++= Seq(
  "-feature",
  "-unchecked",
  "-language:implicitConversions",
  "-language:postfixOps",
  "-Ymacro-annotations",
  // All lints
  "-Xlint",
  // All unused checks (adds patvars, explicits, synthetics)
  "-Wunused",
  "-Wdead-code",
  "-Wextra-implicit",
  "-Wnumeric-widen",
  "-Wmultiarg-infix",
  "-Woctal-literal",
  "-Wunnamed-boolean-literal",
  "-Wperformance",
  "-Wmacros:after",
  "-Wvalue-discard",
  "-Wtostring-interpolated",
  // Too noisy:
  // "-Wnonunit-statement"
  "-Werror",
)
