# Overview

It's unfortunate that JMeter doesn't come with a built-in SMPP sampler.

# Setup

```sh
export JMETER_DIR="PATH_TO_YOUR_JMETER_DIR"

mvn clean package
cp target/jmeter-smpp-sampler-1.0.0-SNAPSHOT.jar $JMETER_DIR/lib/ext
```

Make sure to include the jsmpp jar in `lib/ext` of jmeter directory as well.

```sh
cp ~/.m2/repository/org/jsmpp/jsmpp/3.0.2/jsmpp-3.0.2.jar $YOUR_JMETER_DIR/lib/ext
```

Then, launch JMeter, add a `Java Request` sampler, and for the path field, type `kh.com.mycompany.MySMPPSampler`

Configure the parameters properly, and then you should be able to run it!
